package core;

import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Connection {
    
    public static final int MAX_MSG = 8196;

    static Duration idleTimeout = Duration.ofMinutes(3);          // configurable

    private SocketChannel channel;
    private ByteBuffer readBuffer = ByteBuffer.allocate(4 + MAX_MSG);
    private ByteBuffer writeBuffer = ByteBuffer.allocate(4 + MAX_MSG);
    private byte[] response;
    private long lastActiveTime;
    private long expireAt;
    private Node node;
    private int msgId;

    public void updateActivity(){
        this.lastActiveTime = System.nanoTime();
        this.expireAt = lastActiveTime + idleTimeout.toNanos();
    }

    public SocketChannel getChannel(){
        return this.channel;
    }

    public void setChannel(SocketChannel channel){
        this.channel= channel;
    }

    public ByteBuffer getByteByffer(){
        return this.readBuffer;
    }

    public void setByteBuffer(ByteBuffer buffer){
        this.readBuffer= buffer;
    }


    public ByteBuffer getWriteBuffer(){
        return writeBuffer;
    }

    public void appendResponse(byte[] body){
        int needed = 4 + body.length;
        if(writeBuffer.remaining() < needed){
            ByteBuffer bigger = ByteBuffer.allocate(Math.max(writeBuffer.capacity() * 2, writeBuffer.position() + needed));
            writeBuffer.flip();
            bigger.put(writeBuffer);
            writeBuffer = bigger;
        }
        writeBuffer.putInt(body.length);
        writeBuffer.putInt(msgId);
        writeBuffer.put(body);
    }

    public boolean hasPendingOutput(){
        return writeBuffer.position() > 0;
    }

    public byte[] getResponse() {
        return response;
    }

    public void setResponse(byte[] response) {
        this.response = response;
    }

    public long getLastActiveTime() {
        return lastActiveTime;
    }

    public void setLastActiveTime(long lastActiveTime) {
        this.lastActiveTime = lastActiveTime;
    }

    public Node getNode() {
        return node;
    }

    public void setNode(Node node) {
        this.node = node;
    }

    public long getExpireAt() {
        return expireAt;
    }

    public int getMsgId() {
        return msgId;
    }

    public void setMsgId(int msgId) {
        this.msgId = msgId;
    }
}
