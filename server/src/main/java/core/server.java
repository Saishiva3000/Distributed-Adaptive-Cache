package core;

import engine.EvictionPolicy;
import engine.IncrementalHashMap;
import engine.KeyValueStore;
import engine.LRUPolicy;
import engine.TTLMinHeap;
import protocol.ErrorReply;
import protocol.Serializer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

public class server {

    // Largest request body we accept. The read buffer holds 4 (length) + MAX_MSG.
    static final int MAX_MSG = Connection.MAX_MSG;
    static final IdleConnections idleConnections = new IdleConnections();

    private final CommandExecutor commandExecutor = new CommandExecutor();
    public static final TTLMinHeap<String,String> ttlHeap= new TTLMinHeap<>();
    public static final IncrementalHashMap<String,String> hashMap = new IncrementalHashMap<>();
    static long maxMemory = 64 * 1024 * 1024;          // configurable
    static long usedMemory =0 ;
    static EvictionPolicy<String,String> policy = new LRUPolicy<>();

    public void start(){
        Thread thread = new Thread(()->{
        try {
            ServerSocketChannel channel = ServerSocketChannel.open();
            channel.configureBlocking(false);
            channel.bind(new InetSocketAddress("localhost",4050));
            Selector selector = Selector.open();
            channel.register(selector,SelectionKey.OP_ACCEPT);

            while(true){
                long timeout = calculateTimeout();
                selector.select(timeout);

                Set<SelectionKey> set = selector.selectedKeys();
                Iterator<SelectionKey> it = set.iterator();
                while(it.hasNext()){

                    SelectionKey key = it.next();
                    it.remove();
                    try {
                        if(key.isAcceptable()){
                            ServerSocketChannel server = (ServerSocketChannel)key.channel();
                            SocketChannel client = server.accept();
                            if(client == null) continue;
                            client.configureBlocking(false);
                            Connection connection = new Connection();
                            connection.setChannel(client);
                            client.register(selector, SelectionKey.OP_READ, connection);
                            idleConnections.addConnection(connection);
                            System.out.println("created socket");
                        }
                        if(key.isValid() && key.isReadable()){
                            handleRead(key);
                            if(key.isValid()){          // handleRead closes the connection on EOF
                                Connection connection = (Connection) key.attachment();
                                idleConnections.updateConnection(connection);
                            }
                        }
                        if(key.isValid() && key.isWritable()){
                            writeProcess(key);
                            Connection connection = (Connection) key.attachment();
                            idleConnections.updateConnection(connection);
                        }
                    } catch (Exception e) {
                        System.err.println("closing connection: " + e);
                        closeConnection(key);
                    }
                }
                processIdleTimeouts();
                processStorageExpires();
                processEviction();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    });

    thread.start();
    }

    private void processIdleTimeouts() throws IOException {
        Node head = idleConnections.getHead();
        while(head != null && head.getConnection().getExpireAt() < System.nanoTime()){
            idleConnections.removeConnection(head.getConnection());
            head.getConnection().getChannel().close();
            head = idleConnections.getHead();
        }
    }

    private void processStorageExpires() {
        KeyValueStore<String,String> keyValueStore = ttlHeap.peek();
        while (keyValueStore != null && keyValueStore.getExpiresAt() <= KeyValueStore.now()){
            removeEntry(keyValueStore);
            keyValueStore = ttlHeap.peek();
        }
    }

    public void handleRead(SelectionKey key) throws IOException {
        Connection connection = (Connection) key.attachment();
        SocketChannel client = (SocketChannel) key.channel();
        ByteBuffer buffer = connection.getByteByffer();
        int n = client.read(buffer);
        if(n == -1){
            closeConnection(key);
            return;
        }

        buffer.flip();
        while (buffer.remaining() >= 4) {
            int length = buffer.getInt(buffer.position());
            if(length < 4 || length > MAX_MSG){
                throw new ProtocolException("bad request length " + length);
            }
            if(buffer.remaining() < 4 + length){
                break;
            }

            buffer.getInt();
            ByteBuffer body = buffer.slice(buffer.position(), length);
            int msgId = body.getInt();
            buffer.position(buffer.position() + length);

            List<String> cmd = parseRequest(body);
            Object result = execute(cmd);
            connection.appendResponse(new Serializer().encode(result));
            connection.setMsgId(msgId);
        }
        buffer.compact();

        if(connection.hasPendingOutput()){
            writeProcess(key);
        }
    }

    public static List<String> parseRequest(ByteBuffer body) throws ProtocolException {
        if(body.remaining() < 4) throw new ProtocolException("missing argument count");
        int nargs = body.getInt();
        if(nargs < 0 || nargs > MAX_MSG) throw new ProtocolException("bad argument count " + nargs);

        List<String> args = new ArrayList<>(nargs);
        for (int i = 0; i < nargs; i++) {
            if(body.remaining() < 4) throw new ProtocolException("truncated argument length");
            int wordLength = body.getInt();
            if(wordLength < 0 || wordLength > body.remaining()) throw new ProtocolException("bad argument length " + wordLength);
            byte[] word = new byte[wordLength];
            body.get(word);
            args.add(new String(word, StandardCharsets.UTF_8));
        }
        if(body.hasRemaining()) throw new ProtocolException("trailing bytes after arguments");
        return args;
    }

    private Object execute(List<String> cmd){
        try {
            return commandExecutor.execute(cmd);
        } catch (RuntimeException e) {
            e.printStackTrace();
            return new ErrorReply("ERR internal error: " + e);
        }
    }

    public void writeProcess(SelectionKey key) throws IOException{
        SocketChannel client = (SocketChannel)key.channel();
        Connection connection = (Connection) key.attachment();
        ByteBuffer out = connection.getWriteBuffer();

        out.flip();
        while (out.hasRemaining()) {
            if(client.write(out) == 0) break;
        }
        out.compact();

        if(connection.hasPendingOutput()){
            key.interestOps(key.interestOps() | SelectionKey.OP_WRITE);
        } else {
            key.interestOps(key.interestOps() & ~SelectionKey.OP_WRITE);
        }
    }

    private void closeConnection(SelectionKey key){
        key.cancel();

        try {
            key.channel().close();
            idleConnections.removeConnection((Connection) key.attachment());
        } catch (IOException ignored) {
        }
    }

    public static class ProtocolException extends IOException {
        public ProtocolException(String message){ super(message); }
    }

    public long calculateTimeout(){
        Node head = idleConnections.getHead();
        KeyValueStore<String,String> nextExpiry = ttlHeap.peek();
        if(head == null && nextExpiry == null){
            return 0;
        }
        long timeout = Long.MAX_VALUE;
        if(head != null){
            timeout = Duration.ofNanos(head.getConnection().getExpireAt() - System.nanoTime()).toMillis();
        }
        if(nextExpiry != null){
            timeout = Math.min(timeout,nextExpiry.getExpiresAt() - KeyValueStore.now());
        }
        return Math.max(1,timeout);
    }

    public void processEviction(){
        while (usedMemory > maxMemory){
            KeyValueStore<String,String> evict = null;
            for(int i =0; i< 5;i++){
                KeyValueStore<String,String> keyValueStore = hashMap.getRandom();
                if(keyValueStore == null){
                    break;
                }
                if(evict == null || policy.score(keyValueStore) < policy.score(evict)){
                    evict = keyValueStore;
                }
            }
            if(evict == null){
                break;
            }
            removeEntry(evict);
        }
    }

    public static void removeEntry(KeyValueStore<String,String> keyValue){
        hashMap.remove(keyValue.getKey());
        if(keyValue.getHeapIndex() != -1) ttlHeap.remove(keyValue.getHeapIndex());
        usedMemory-=keyValue.sizeOf();
    }

    public static void main(String[] args) {
        server server = new server();
        server.start();
    }

}
