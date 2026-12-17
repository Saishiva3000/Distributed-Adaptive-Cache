
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
public class server {

    ExecutorService executor = Executors.newFixedThreadPool(5);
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

                    if(key.isAcceptable()){

                        System.out.println("created socket");

                        ServerSocketChannel server = (ServerSocketChannel)key.channel();
                        SocketChannel client = server.accept();
                        client.configureBlocking(false);
                        Connection connection = new Connection();
                        SelectionKey k = client.register(selector, SelectionKey.OP_READ);
                        connection.setChannel(client);
                        k.attach(connection);

                    }
                    if(key.isReadable()){
                        System.out.println("read");
                        SocketChannel client = (SocketChannel)key.channel();
                        try {
                            processRequest(key,client);
                            selector.wakeup();
                            System.err.println("now it's write time");
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                        
                    }
                    if(!key.isValid()) continue;
                    if(key.isWritable()){
                        writeProcess(key);   
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    });

    thread.start();
    }


    public void readFull(SelectionKey key , SocketChannel client) throws IOException{
        Connection connection = (Connection)key.attachment();
        ByteBuffer buffer = connection.getByteByffer();
        if(connection.getState().equals(Connection.State.READ_LENGTH)){
            int lenRead = client.read(buffer);
            if(lenRead == -1){
                client.close();
                return;
            }

            if(lenRead == 0){
                key.interestOps(
                    key.interestOps() | SelectionKey.OP_READ
                );
                return;
            }

            if(buffer.position()<4){
                key.interestOps(
                        key.interestOps() | SelectionKey.OP_READ
                );
                return ;
            }
            buffer.flip();
            int length = buffer.getInt();
            connection.setLength(length);
            connection.setOffset(connection.getOffset() + 4);
            buffer.compact();
            if(length<4 || length>8196){
                throw new IllegalArgumentException();
            }
            connection.setState(Connection.State.READ_BODY);
        }

        if(buffer.position() >= connection.getLength()){
            buffer.flip();
            ByteBuffer parseBuffer = ByteBuffer.wrap(buffer.array(), 0, connection.getLength());
            connection.addBuffer(parseBuffer);
            buffer.clear();
            connection.setOffset(connection.getOffset() + connection.getLength());
        }

        while (connection.getOffset() < connection.getLength()+4) {
            int lenRead = client.read(buffer);
            if(lenRead == -1){
                client.close();
                return ;
            }
            if(lenRead == 0){
                key.interestOps(
                    key.interestOps() | SelectionKey.OP_READ
                );
                return ;
            }
            buffer.flip();
            ByteBuffer parseBuffer = ByteBuffer.wrap(buffer.array(), 0, lenRead);
            connection.addBuffer(parseBuffer);
            buffer.clear();
            connection.setOffset(connection.getOffset() + lenRead);
        }
        connection.setState(Connection.State.PROCESSING_REQUEST);
        key.interestOps(
                key.interestOps() & ~SelectionKey.OP_READ
        );
    }

    public void writeProcess(SelectionKey key) throws IOException{
        System.out.println("write");
        SocketChannel client = (SocketChannel)key.channel();
        Connection connection = (Connection) key.attachment();
        byte[] response = connection.getResponse();
        int length = response.length;
        ByteBuffer buffer = ByteBuffer.allocate(length+4);
        buffer.putInt(length);
        buffer.put(response);
        buffer.flip();
        while (buffer.hasRemaining()){
            int offset = client.write(buffer);

            if(offset == -1){
                key.interestOps(
                        (key.interestOps() | SelectionKey.OP_READ) & ~ SelectionKey.OP_WRITE
                );
                return;
            }
            if(offset == 0){
                key.interestOps(
                        key.interestOps() | SelectionKey.OP_WRITE
                );
                return;
            }
        }
        if(!buffer.hasRemaining()){
            key.interestOps(
                    (key.interestOps() | SelectionKey.OP_READ) & ~ SelectionKey.OP_WRITE
            );
            return;
        }
    }

    public static  String parse(SelectionKey key){
        Connection connection = (Connection)key.attachment();
        Queue<ByteBuffer> penBuffers = connection.getPendingBuffers();
        StringBuilder builder = new StringBuilder();
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        ByteBuffer extraBuffer = ByteBuffer.allocate(8196);
        if(!penBuffers.isEmpty()) {
            ByteBuffer buffer = penBuffers.peek();
            buffer.flip();
            int nargs = buffer.getInt();
            int extraLength = 0;
            int wordCount = 0;

            while (wordCount<= nargs && !penBuffers.isEmpty()) {
                buffer = penBuffers.peek();
                if (extraBuffer.position() > 0) {
                    byte[] wordByte = new byte[extraLength];
                    int index = 0;
                    while (index < extraLength && buffer.hasRemaining()) {
                        wordByte[index] = buffer.get();
                        index++;
                    }
                    builder.append(new String(wordByte, StandardCharsets.UTF_8));
                    builder.append(" ");
                    wordCount++;
                    extraBuffer.clear();
                    extraLength = 0;
                }
                while (buffer.hasRemaining()) {
                    int wordLength = buffer.getInt();
                    byte[] wordByte = new byte[wordLength];
                    int index = 0;
                    while (index < wordLength && buffer.hasRemaining()) {
                        wordByte[index] = buffer.get();
                        index++;
                    }
                    if (index < wordLength) {
                        extraBuffer.put(wordByte, 0, index);
                        extraLength = wordLength - index - 1;
                        break;
                    } else {
                        builder.append(new String(wordByte, StandardCharsets.UTF_8));
                        builder.append(" ");
                        wordCount++;
                    }
                }
                penBuffers.poll();
            }
        }
        return builder.toString();
    }

    public void processRequest(SelectionKey key, SocketChannel client) throws IOException {
        Connection connection = (Connection) key.attachment();
        readFull(key, client);
        if(!connection.getState().equals(Connection.State.PROCESSING_REQUEST)){
            return;
        }
        String request = parse(key);
        List<String> cmds = List.of(request.split("\\s+"));
        Object object = commandExecutor.execute(cmds);
        Serializer serializer = new Serializer();
        byte[] response = serializer.encode(object);
        connection.setResponse(response);
        connection.setState(Connection.State.WRITING_RESPONSE);
        writeProcess(key);
        connection.setState(Connection.State.READ_LENGTH);
        connection.setOffset(0);
        connection.setLength(0);
        connection.getByteByffer().clear();
    }

    public static void main(String[] args) {
        server server = new server();
        server.start();
    }

}
