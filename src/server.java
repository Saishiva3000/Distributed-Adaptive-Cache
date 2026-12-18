
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class server {

    // Largest request body we accept. The read buffer holds 4 (length) + MAX_MSG.
    static final int MAX_MSG = Connection.MAX_MSG;
    static final IdleConnections idleConnections = new IdleConnections();

    private final CommandExecutor commandExecutor = new CommandExecutor();
    private final TTLMinHeap<String,String> ttlHeap= commandExecutor.getTTLHeap();
    private final IncrementalHashMap<String,String> hashMap = new IncrementalHashMap<>();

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
                            Connection connection = (Connection) key.attachment();
                            idleConnections.updateConnection(connection);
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
        while (keyValueStore != null && keyValueStore.getExpiresAt() < Duration.ofNanos(System.nanoTime()).toMillis()){
            ttlHeap.remove(keyValueStore.getHeapIndex());
            hashMap.remove(keyValueStore.getKey());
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
            buffer.position(buffer.position() + length);

            List<String> cmd = parseRequest(body);
            Object result = execute(cmd);
            connection.appendResponse(new Serializer().encode(result));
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

    static class ProtocolException extends IOException {
        ProtocolException(String message){ super(message); }
    }

    public long calculateTimeout(){
        Node head = idleConnections.getHead();
        if(head == null){
            return 0;
        }
        long timeoutNanos = head.getConnection().getExpireAt() - System.nanoTime();
        return Math.max(1,Duration.ofNanos(timeoutNanos).toMillis());
    }

    public static void main(String[] args) {
        server server = new server();
        server.start();
    }

}
