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
    private Queue<ByteBuffer> pendingBuffers = new ConcurrentLinkedQueue<>();
    private State state = State.READ_LENGTH;
    private byte[] response;
    private int length = 0;
    private int offset = 0;
    private long lastActiveTime;
    private long expireAt;
    private Node node;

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

    public Queue<ByteBuffer> getPendingBuffers(){
        return this.pendingBuffers;
    }

    public void setState(State state){
        this.state = state;
    }

    public State getState(){
        return this.state;
    }

    public int getLength(){
        return length;
    }

    public void setLength(int len){
        this.length = len;
    }

    public int getOffset(){
        return offset;
    }

    public void setOffset(int len){
        this.offset = len;
    }

    public void addBuffer(ByteBuffer buffer){
        pendingBuffers.add(buffer);
    }

    public enum State {
        READ_LENGTH,
        READ_RESPONSECODE,
        READ_BODY,
        PROCESSING_REQUEST,
        WRITING_RESPONSE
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
}
