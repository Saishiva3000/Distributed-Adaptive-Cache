import java.security.Key;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;

public class Bucket<K,V> {

    private KeyValueStore<K,V> head;

    public Bucket(K key, V value) {
        this.head = new KeyValueStore<>(key,value);
        head.setNext(null);
    }

    public Bucket(K key, V value,long lastAccessTime,int counter) {
        this.head = new KeyValueStore<>(key,value);
        head.setCounter(counter);
        head.setLastAccessTime(lastAccessTime);
        head.setNext(null);
    }

    public Bucket(KeyValueStore<K,V> head){
        this.head = head;
    }

    public void addEntry(K key, V value){
        KeyValueStore<K,V> existing = this.getEntry(key);
        if(existing != null){
            existing.setValue(value);
            return;
        }
        KeyValueStore<K,V> keyValueStore = new KeyValueStore<>(key,value);
        keyValueStore.setNext(head);
        head = keyValueStore;
    }

    public void addEntry(K key,V value,long lastAccessTime,int counter){
        KeyValueStore<K,V> existing = this.getEntry(key);
        if(existing != null){
            existing.setValue(value);
            return;
        }
        KeyValueStore<K,V> keyValueStore = new KeyValueStore<>(key,value);
        keyValueStore.setLastAccessTime(lastAccessTime);
        keyValueStore.setCounter(counter);
        keyValueStore.setNext(head);
        head = keyValueStore;
    }

    public KeyValueStore<K,V> getEntry(K key){
        KeyValueStore<K,V> temp = head;
        while (temp != null){
            if(temp.getKey().equals(key)){
                return temp;
            }
            temp = temp.getNext();
        }
        return null;
    }

    public KeyValueStore<K,V> delEntry(K key){
        KeyValueStore<K,V> temp = head;
        if(temp != null && temp.getKey().equals(key)){
            head = temp.getNext();
        }
        while (temp != null && temp.getNext() != null){
            if(temp.getNext().getKey().equals(key)){
                KeyValueStore<K,V> returnValue = temp.getNext();
                temp.setNext(temp.getNext().getNext());
                return returnValue;
            }
            temp = temp.getNext();
        }
        return null;
    }


    public KeyValueStore<K, V> getHead() {
        return head;
    }

    public KeyValueStore<K,V> getRandom(){
        Random random = new Random();
        KeyValueStore<K,V> temp = head;
        int size = 0;
        while(temp != null){
            size++;
            temp = temp.getNext();
        }
        temp = head;
        int r = random.nextInt(size);
        for (int i=0;i<r ;i++){
            temp = temp.getNext();
        }
        return temp;
    }
}
