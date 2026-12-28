package engine;

public interface EvictionPolicy<K,V> {

    void onAccess(KeyValueStore<K,V> keyValue);
    long score(KeyValueStore<K,V> keyValue);
}
