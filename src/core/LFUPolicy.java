package core;

import engine.KeyValueStore;

public class LFUPolicy<K,V> implements EvictionPolicy<K,V> {

    // The counter halves for every minute the key is not used, so old popular keys can be evicted.
    private int decayed(KeyValueStore<K, V> keyValue) {
        long idleMinutes = (KeyValueStore.now() - keyValue.getLastAccessTime()) / 60_000;
        return keyValue.getCounter() >> Math.min(31, idleMinutes);
    }

    @Override
    public void onAccess(KeyValueStore<K, V> keyValue) {
        keyValue.setCounter(decayed(keyValue));
        keyValue.updateLastActive();
        keyValue.incrementFrequency();
    }

    @Override
    public long score(KeyValueStore<K, V> keyValue) {
        return decayed(keyValue);
    }
}
