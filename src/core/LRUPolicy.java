package core;

import engine.KeyValueStore;

public class LRUPolicy<K,V> implements EvictionPolicy<K,V> {

    @Override
    public void onAccess(KeyValueStore<K, V> keyValue) {
        keyValue.updateLastActive();
    }

    @Override
    public long score(KeyValueStore<K, V> keyValue) {
        return keyValue.getLastAccessTime();
    }
}
