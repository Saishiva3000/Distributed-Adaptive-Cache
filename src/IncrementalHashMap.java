import java.lang.reflect.Array;
import java.time.Duration;
import java.util.Random;

public class IncrementalHashMap <K,V>{

    private Table<K,V> newTable = null;
    private Table<K,V> oldTable = new Table<>(8);
    private static final int MAX_LOAD_FACTOR = 8;
    private boolean REHASHING_TRIGGERED = false;
    private int noOfEntries = 0;
    private int migratePosition = 0;
    private int REHASHING_WORK = 128;

    public Integer put(K key,V value){
        int triggerFactor = (int) (MAX_LOAD_FACTOR*oldTable.getSize());
        if(!REHASHING_TRIGGERED && noOfEntries > triggerFactor){
            triggerRehashing();
        }
        long lastAccessTime = getOldLastAccessTime(key);
        int counter = getOldCounter(key);
        if(REHASHING_TRIGGERED){
            int newIndex = (key.hashCode() & newTable.getMash());
            Bucket<K,V> bucket = newTable.getBucket(newIndex);
            if(bucket == null){
                bucket = new Bucket<>(key,value,lastAccessTime,counter);
                newTable.setBucket(newIndex,bucket);
                deleteOldEntry(key);
                helpRehashing();
                noOfEntries++;
                return 1;
            }
            bucket.addEntry(key,value,lastAccessTime,counter);
            deleteOldEntry(key);
            helpRehashing();
        }
        else {
            int index = key.hashCode() & oldTable.getMash();
            Bucket<K,V> bucket = oldTable.getBucket(index);
            if(bucket == null){
                bucket = new Bucket<>(key,value,lastAccessTime,counter);
                oldTable.setBucket(index,bucket);
                noOfEntries++;
                return 1;
            }
            bucket.addEntry(key,value);
        }
        noOfEntries++;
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
        if(REHASHING_TRIGGERED){
            int index = key.hashCode() & newTable.getMash();
            Bucket<K,V> newTableBucket = newTable.getBucket(index);
            if(newTableBucket == null){
                int oldIndex = key.hashCode() & oldTable.getMash();
                Bucket<K,V> oldTableBucket = oldTable.getBucket(oldIndex);
                if(oldTableBucket != null){
                    oldTableBucket.delEntry(key);
                    return 1;
                }
                return 0;
            }
            KeyValueStore<K,V> keyValueStore = newTableBucket.delEntry(key);
            if(keyValueStore == null){
                index = key.hashCode() & oldTable.getMash();
                Bucket<K,V> oldTableBucket = oldTable.getBucket(index);
                if(oldTableBucket == null){
                    return 0;
                }
                oldTableBucket.delEntry(key);
            }
            helpRehashing();
        }
        else {
            int index = key.hashCode() & oldTable.getMash();
            Bucket<K,V> oldTableBucket = oldTable.getBucket(index);
            if(oldTableBucket == null){
                return 0;
            }
            oldTableBucket.delEntry(key);
        }
        return 1;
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
                    int index = head.getKey().hashCode() & newTable.getMash();
                    Bucket<K,V> newBucket = newTable.getBucket(index);
                    long lastAccessTime = getOldLastAccessTime(head.getKey());
                    int counter = getOldCounter(head.getKey());
                    if(newBucket == null){
                        newBucket = new Bucket<>(head.getKey(),head.getValue(),lastAccessTime,counter);
                        newTable.setBucket(index,newBucket);
                        head = head.getNext();
                        continue;
                    }
                    newBucket.addEntry(head.getKey(), head.getValue(),lastAccessTime,counter);
                    head = head.getNext();
                }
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

    private void deleteOldEntry(K key){
        int oldIndex = (key.hashCode() & oldTable.getMash());
        Bucket<K,V> oldBucket = oldTable.getBucket(oldIndex);
        if(oldBucket != null){
            oldBucket.delEntry(key);
        }
    }

    private long getOldLastAccessTime(K key){
        int index = key.hashCode() & oldTable.getMash();
        Bucket<K,V> bucket = oldTable.getBucket(index);
        if(bucket != null){
            KeyValueStore<K,V> keyValueStore = bucket.getEntry(key);
            return keyValueStore != null ? Duration.ofNanos(System.nanoTime()).toMillis() : keyValueStore.getLastAccessTime();
        }
        return Duration.ofNanos(System.nanoTime()).toMillis();
    }

    private int getOldCounter(K key){
        int index = key.hashCode() & oldTable.getMash();
        Bucket<K,V> bucket = oldTable.getBucket(index);
        if(bucket != null){
            KeyValueStore<K,V> keyValueStore = bucket.getEntry(key);
            return keyValueStore != null ? 1:keyValueStore.getCounter();
        }
        return 1;
    }

    public KeyValueStore<K,V> getRandom(){
        Random random = new Random();
        if(REHASHING_TRIGGERED){
            while (true){
                int newIndex = random.nextInt(newTable.getSize());
                Bucket<K,V> newBucket = newTable.getBucket(newIndex);
                if(newBucket == null){
                    continue;
                }
                return newBucket.getRandom();
            }
        }
        while (true){
            int oldIndex = random.nextInt(oldTable.getSize());
            Bucket<K,V> oldBucket = newTable.getBucket(oldIndex);
            if(oldBucket == null){
                continue;
            }
            return oldBucket.getRandom();
        }
    }
}
