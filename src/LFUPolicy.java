public class LFUPolicy<K,V> implements EvictionPolicy<K,V>{
    @Override
    public void onAccess(KeyValueStore<K, V> keyValue) {
        keyValue.incrementFrequency();
    }

    @Override
    public long score(KeyValueStore<K, V> keyValue) {
        return keyValue.getCounter();
    }
}
