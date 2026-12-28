package engine;

import java.util.Random;

public class Bucket<K,V> {

    private static final Random random = new Random();

    private KeyValueStore<K,V> head;

    public Bucket(K key, V value) {
        this.head = new KeyValueStore<>(key,value);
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

    // Adds an existing node (used by rehashing), so the TTL heap keeps pointing at the same object.
    public void addNode(KeyValueStore<K,V> node){
        node.setNext(head);
        head = node;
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
            return temp;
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
        KeyValueStore<K,V> temp = head;
        int size = 0;
        while(temp != null){
            size++;
            temp = temp.getNext();
        }
        if(size == 0){
            return null;
        }
        temp = head;
        int r = random.nextInt(size);
        for (int i=0;i<r ;i++){
            temp = temp.getNext();
        }
        return temp;
    }
}
