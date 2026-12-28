package client;

import core.Connection;
import protocol.Deserializer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Scanner;

public class client {

    static Scanner in = new Scanner(System.in);

    public static void event_loop(SelectionKey key) throws IOException{
        Selector selector = (Selector)key.selector();
        SocketChannel channel = (SocketChannel)key.channel();
         while(true){
            selector.select();

            Iterator<SelectionKey> it = selector.selectedKeys().iterator();
            if(it.hasNext()){

                SelectionKey key1 = it.next();
                it.remove();

                if(key1.isWritable()){
                    writeProcess(key1);
                }
                if(key1.isReadable()){
                    readReply(key1);
                }

            }
         }
    }

    // Prints the reply once all of [len][body] has arrived, then goes back to writing.
    private static void readReply(SelectionKey key) throws IOException{
        SocketChannel client = (SocketChannel)key.channel();
        Connection connection = (Connection)key.attachment();
        ByteBuffer buffer = connection.getByteByffer();
        if(client.read(buffer) == -1){
            throw new IOException("server closed the connection");
        }

        buffer.flip();
        if(buffer.remaining() < 4 || buffer.remaining() < 4 + buffer.getInt(buffer.position())){
            buffer.compact();
            return;
        }
        byte[] body = new byte[buffer.getInt()];
        buffer.get(body);
        buffer.compact();

        Object reply = new Deserializer(body).decode();
        System.out.println(reply == null ? "(nil)" : reply);
        key.interestOps(
            (key.interestOps() | SelectionKey.OP_WRITE) & ~SelectionKey.OP_READ
        );
    }

    public static ByteBuffer formatter(String msg){
        String[] tokens = msg.trim().split("\\s+");
        byte[][] encodedArgs = new byte[tokens.length][];
        int bodylength = 4;

        for(int i=0;i<tokens.length;i++){
            encodedArgs[i] = tokens[i].getBytes(StandardCharsets.UTF_8);
            bodylength+= 4+encodedArgs[i].length;
        }

        ByteBuffer buffer = ByteBuffer.allocate(4+bodylength);
        buffer.putInt(bodylength);
        buffer.putInt(encodedArgs.length);
        
        for(byte[] args : encodedArgs){
            buffer.putInt(args.length);
            buffer.put(args);
        }
        return buffer;
    }

    public static void writeProcess(SelectionKey key) throws IOException{

        String msg = in.nextLine();
        SocketChannel channel = (SocketChannel)key.channel();

        ByteBuffer buffer = formatter(msg);
        buffer.flip();

        while(buffer.hasRemaining()){
            int write = channel.write(buffer);

            if(write == -1){
                key.interestOps(
                    (key.interestOps() | SelectionKey.OP_READ) & ~SelectionKey.OP_WRITE
                );
                return;
            }

            if(write == 0){
                key.interestOps(
                    (key.interestOps() | SelectionKey.OP_WRITE) & ~SelectionKey.OP_READ
                );
                return;
            }
        }
        if(!buffer.hasRemaining()){
            key.interestOps(
                (key.interestOps() | SelectionKey.OP_READ ) & ~SelectionKey.OP_WRITE
            );
        }
    }

    public static void main(String[] args) throws IOException {
        SocketChannel channel = SocketChannel.open();
        Selector selector = Selector.open();
        channel.configureBlocking(false);
        channel.connect(new InetSocketAddress("localhost",4050));
        channel.register(selector,SelectionKey.OP_WRITE,new Connection());
        while(!channel.finishConnect()){
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
        event_loop(channel.keyFor(selector));
    }
}
