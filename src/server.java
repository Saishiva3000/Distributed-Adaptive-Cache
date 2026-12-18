
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class server {

    // Largest request body we accept. The read buffer holds 4 (length) + MAX_MSG.
    static final int MAX_MSG = Connection.MAX_MSG;
    static final

    private CommandExecutor commandExecutor = new CommandExecutor();

    public void start(){
        Thread thread = new Thread(()->{
        try {
            ServerSocketChannel channel = ServerSocketChannel.open();
            channel.configureBlocking(false);
            channel.bind(new InetSocketAddress("localhost",4050));
            Selector selector = Selector.open();
            channel.register(selector,SelectionKey.OP_ACCEPT);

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
        } catch (IOException ignored) {
        }
    }

    static class ProtocolException extends IOException {
        ProtocolException(String message){ super(message); }
    }

    public static void main(String[] args) {
        server server = new server();
        server.start();
    }

}
