package gateway;

import core.Connection;
import core.server;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class NodeClient {

    static final int MAX_MSG = Connection.MAX_MSG;
    private SocketChannel socketChannel;
    private AtomicInteger nextId = new AtomicInteger(0);
    private ExecutorService pool = Executors.newCachedThreadPool();
    private ConcurrentHashMap<Integer, CompletableFuture<ByteBuffer>> waiters = new ConcurrentHashMap<>();

    public NodeClient(String host, int port) throws IOException {
        socketChannel = SocketChannel.open();
        socketChannel.connect(new InetSocketAddress(host,port));
        Thread thread = new Thread(() -> {
            try {
                read();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        },"Reader - "+port);
        thread.setDaemon(true);
        thread.start();
    }

    public void call(ByteBuffer buffer)  {
        int firstId = 0;
        try {
            firstId = sendRpc(buffer);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        try {
            ByteBuffer byteBuffer= waitWithRetry(firstId,3);
        } catch (ExecutionException e) {
            throw new RuntimeException(e);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public int sendRpc(ByteBuffer buffer) throws IOException {
        int id = nextId.incrementAndGet();
        CompletableFuture<ByteBuffer> future = new CompletableFuture<>();
        waiters.put(id,future);
        handleWrite(buffer);
        return id;
    }

    public ByteBuffer waitReply(int id) throws ExecutionException, InterruptedException {
        CompletableFuture<ByteBuffer> future = waiters.get(id);
        try {
            return future.get(1, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
             return null;
        }finally {
            waiters.remove(id);
        }
    }

    public ByteBuffer waitWithRetry(int firstId,int maxRetries) throws ExecutionException, InterruptedException, IOException {
        int rpcId = firstId;
        for (int attempt=1;;attempt++){
            ByteBuffer buffer = waitReply(rpcId);
            if(buffer != null || attempt == maxRetries) return buffer;
            rpcId = sendRpc(buffer);
        }
    }

    public void read() throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(MAX_MSG);
        while (true){
            int n = socketChannel.read(buffer);
            if(n == -1){
                throw new EOFException();
            }
            buffer.flip();
            while(buffer.remaining() >= 4){
                int length = buffer.getInt(buffer.position());
                if(length < 4 || length >MAX_MSG){
                    throw new server.ProtocolException("");
                }
                if(buffer.remaining() < 4 + length){
                    break;
                }
                int inReplyTo = buffer.getInt(buffer.position()+4);
                CompletableFuture<ByteBuffer> future = waiters.get(inReplyTo);
                if(future == null){
                    throw new server.ProtocolException("");
                }
                future.complete(buffer);
            }
            buffer.compact();
        }
    }

    public void handleWrite(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()){
            socketChannel.write(buffer);
        }
    }
}
