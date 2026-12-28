package engine;

import java.util.Random;

public class IncrementalHashMap <K,V>{

    private Table<K,V> newTable = null;
    private Table<K,V> oldTable = new Table<>(8);
    private static final int MAX_LOAD_FACTOR = 8;
    private boolean REHASHING_TRIGGERED = false;
    private int noOfEntries = 0;
    private int migratePosition = 0;
    private int REHASHING_WORK = 128;
    private final Random random = new Random();

    public Integer put(K key,V value){
        KeyValueStore<K,V> existing = getKeyValue(key);
        if(existing != null){
            existing.setValue(value);
            return 1;
        }
        int triggerFactor = (int) (MAX_LOAD_FACTOR*oldTable.getSize());
        if(!REHASHING_TRIGGERED && noOfEntries > triggerFactor){
            triggerRehashing();
        }
        Table<K,V> table = REHASHING_TRIGGERED ? newTable : oldTable;
        int index = key.hashCode() & table.getMash();
        Bucket<K,V> bucket = table.getBucket(index);
        if(bucket == null){
            table.setBucket(index,new Bucket<>(key,value));
        }
        else {
            bucket.addEntry(key,value);
        }
        noOfEntries++;
        if(REHASHING_TRIGGERED){
            helpRehashing();
        }
        return 1;
    }

    public V get(K key){
        KeyValueStore<K,V> keyValueStore = null;
        if(REHASHING_TRIGGERED){
            int index = key.hashCode() & newTable.getMash();
            Bucket<K,V> newTableBucket = newTable.getBucket(index);
            if(newTableBucket != null){
                keyValueStore = newTableBucket.getEntry(key);
            }
            if(keyValueStore == null){
                index = key.hashCode() & oldTable.getMash();
                Bucket<K,V> oldTableBucket = oldTable.getBucket(index);
                if(oldTableBucket == null){
                    return null;
                }
                KeyValueStore<K,V> keyValue = oldTableBucket.getEntry(key);
                return keyValue == null ? null : keyValue.getValue();
            }
            helpRehashing();
        }
        else{
            int index = key.hashCode() & oldTable.getMash();
            Bucket<K,V> bucket = oldTable.getBucket(index);
            if(bucket == null){
                return null;
            }
            keyValueStore = bucket.getEntry(key);
        }
        return keyValueStore == null ? null : keyValueStore.getValue();
    }

    public KeyValueStore<K,V> getKeyValue(K key){
        KeyValueStore<K,V> keyValueStore = null;
        if(REHASHING_TRIGGERED){
            int index = key.hashCode() & newTable.getMash();
            Bucket<K,V> newTableBucket = newTable.getBucket(index);
            if(newTableBucket != null){
                keyValueStore = newTableBucket.getEntry(key);
            }
            if(keyValueStore == null){
                index = key.hashCode() & oldTable.getMash();
                Bucket<K,V> oldTableBucket = oldTable.getBucket(index);
                if(oldTableBucket == null){
                    return null;
                }
                return oldTableBucket.getEntry(key);
            }
            helpRehashing();
        }
        else{
            int index = key.hashCode() & oldTable.getMash();
            Bucket<K,V> bucket = oldTable.getBucket(index);
            if(bucket == null){
                return null;
            }
            keyValueStore = bucket.getEntry(key);
        }
        return keyValueStore;
    }

    public Integer remove(K key){
        KeyValueStore<K,V> removed = null;
        if(REHASHING_TRIGGERED){
            removed = removeFrom(newTable,key);
        }
        if(removed == null){
            removed = removeFrom(oldTable,key);
        }
        if(REHASHING_TRIGGERED){
            helpRehashing();
        }
        if(removed == null){
            return 0;
        }
        noOfEntries--;
        return 1;
    }

    private KeyValueStore<K,V> removeFrom(Table<K,V> table,K key){
        Bucket<K,V> bucket = table.getBucket(key.hashCode() & table.getMash());
        return bucket == null ? null : bucket.delEntry(key);
    }

    private void triggerRehashing(){
        REHASHING_TRIGGERED = true;
        newTable = new Table<>(oldTable.getSize() * 2);
        migratePosition =0;
    }

    private void helpRehashing(){
        if(migratePosition >= oldTable.getSize()){
            REHASHING_TRIGGERED = false;
            oldTable = newTable;
            newTable = null;
            return;
        }
        if(newTable == null){
            newTable = new Table<>(oldTable.getSize() * 2);
        }
        for (int i =0; i<REHASHING_WORK ;i++){
            Bucket<K,V> bucket = oldTable.getBucket(migratePosition);
            if(bucket != null){
                KeyValueStore<K,V> head = bucket.getHead();
                while(head != null){
                    KeyValueStore<K,V> next = head.getNext();
                    int index = head.getKey().hashCode() & newTable.getMash();
                    Bucket<K,V> newBucket = newTable.getBucket(index);
                    if(newBucket == null){
                        head.setNext(null);
                        newTable.setBucket(index,new Bucket<>(head));
                    }
                    else {
                        newBucket.addNode(head);
                    }
                    head = next;
                }
                oldTable.setBucket(migratePosition,null);
            }
            migratePosition++;
            if(migratePosition >= oldTable.getSize()){
                REHASHING_TRIGGERED = false;
                oldTable = newTable;
                newTable = null;
                return;
            }
        }
    }

    // Random entry for eviction sampling. Returns null only when the map is empty.
    public KeyValueStore<K,V> getRandom(){
        if(noOfEntries == 0){
            return null;
        }
        // While rehashing, entries are in newTable and in the part of oldTable not migrated yet.
        int newSize = REHASHING_TRIGGERED ? newTable.getSize() : 0;
        int oldStart = REHASHING_TRIGGERED ? migratePosition : 0;
        int total = newSize + oldTable.getSize() - oldStart;

        int position = random.nextInt(total);
        for(int i = 0; i < 100 + total; i++){
            Bucket<K,V> bucket = position < newSize
                    ? newTable.getBucket(position)
                    : oldTable.getBucket(oldStart + position - newSize);
            KeyValueStore<K,V> keyValue = bucket == null ? null : bucket.getRandom();
            if(keyValue != null){
                return keyValue;
            }
            // 100 random tries, then walk the buckets in order so this always ends.
            position = i < 100 ? random.nextInt(total) : (position + 1) % total;
        }
        return null;
    }
}
