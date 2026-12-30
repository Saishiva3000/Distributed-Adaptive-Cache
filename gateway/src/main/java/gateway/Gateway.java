package gateway;

import core.Connection;
import protocol.Serializer;
import core.server;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class Gateway {

    private final List<NodeClient> nodes;
    static final int MAX_MSG = Connection.MAX_MSG;

    public Gateway(List<NodeClient> nodes) {
        this.nodes = nodes;
    }

    public ByteBuffer handleRequest(List<String> cmds,ByteBuffer body){
        String key = cmds.get(1);
        return callWithRetry(route(key),body);
    }

//    here i am using key.hashcode()% nodes.size to get the node, use consistent hashing after 20 days


    public NodeClient route(String key){
        return nodes.get(Math.floorMod(key.hashCode(),nodes.size()));
    }

    public ByteBuffer callWithRetry(NodeClient nodeClient,ByteBuffer buffer){
        return nodeClient.call(buffer);
    }

    public void start(){
        Thread thread = new Thread(()->{
            try {
                ServerSocketChannel channel = ServerSocketChannel.open();
                channel.configureBlocking(false);
                channel.bind(new InetSocketAddress("localhost",4000));
                Selector selector = Selector.open();
                channel.register(selector, SelectionKey.OP_ACCEPT);

                while(true){
                    selector.select();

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
                                System.out.println("created socket");
                            }
                            if(key.isValid() && key.isReadable()){
                                handleRead(key);
                            }
                            if(key.isValid() && key.isWritable()){
                                writeProcess(key);
                            }
                        } catch (Exception e) {
                            System.err.println("closing connection: " + e);
                            closeConnection(key);
                        }
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        thread.start();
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
                throw new server.ProtocolException("bad request length " + length);
            }
            if(buffer.remaining() < 4 + length){
                break;
            }

            buffer.getInt();
            ByteBuffer body = buffer.slice(buffer.position(), length);
            buffer.position(buffer.position() + length);
            ByteBuffer next = body.duplicate();
            List<String> cmd = parseRequest(body);
            ByteBuffer response = handleRequest(cmd,next);
            connection.appendResponse(response.array());
        }
        buffer.compact();
        if(connection.hasPendingOutput()){
            writeProcess(key);
        }
    }

    public static List<String> parseRequest(ByteBuffer body) throws server.ProtocolException {
        if(body.remaining() < 4) throw new server.ProtocolException("missing argument count");
        int nargs = body.getInt();
        if(nargs < 0 || nargs > MAX_MSG) throw new server.ProtocolException("bad argument count " + nargs);

        List<String> args = new ArrayList<>(nargs);
        for (int i = 0; i < nargs; i++) {
            if(body.remaining() < 4) throw new server.ProtocolException("truncated argument length");
            int wordLength = body.getInt();
            if(wordLength < 0 || wordLength > body.remaining()) throw new server.ProtocolException("bad argument length " + wordLength);
            byte[] word = new byte[wordLength];
            body.get(word);
            args.add(new String(word, StandardCharsets.UTF_8));
        }
        if(body.hasRemaining()) throw new server.ProtocolException("trailing bytes after arguments");
        return args;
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
        } catch (IOException ignored) {
        }
    }

    static void main(String[] args) {

//        you can create a gateway by creating a config file and adding the things and reading them
        Gateway gateway = new Gateway();
        gateway.start();
    }
}
