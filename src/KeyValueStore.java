import java.time.Duration;
import java.time.Instant;

public class KeyValueStore<K,V> {

    private K key;
    private V value;
    private KeyValueStore<K,V> next;

    private long expiresAt;
    private int heapIndex = -1;

    private long lastAccessTime;
    private int counter = 0;


    public KeyValueStore(K key, V value) {
        this.key = key;
        this.value = value;
    }

    public void updateLastActive(){
        this.lastAccessTime = Duration.ofNanos(System.nanoTime()).toMillis();
    }

    public void incrementFrequency(){
        this.counter++;
    }

    public K getKey() {
        return key;
    }

    public void setKey(K key) {
        this.key = key;
    }

    public V getValue() {
        return value;
    }

    public void setValue(V value) {
        this.value = value;
    }

    public void setNext(KeyValueStore<K, V> next) {
        this.next = next;
    }

    public KeyValueStore<K, V> getNext() {
        return next;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }

    public int getHeapIndex() {
        return heapIndex;
    }

    public void setHeapIndex(int heapIndex) {
        this.heapIndex = heapIndex;
    }

    public long getLastAccessTime() {
        return lastAccessTime;
    }

    public void setLastAccessTime(long lastAccessTime) {
        this.lastAccessTime = lastAccessTime;
    }

    public int getCounter() {
        return counter;
    }

    public void setCounter(int counter) {
        this.counter = counter;
    }

    public long sizeOf(){
        return this.getKey().toString().length() + this.getValue().toString().length() + 64;
    }
}
