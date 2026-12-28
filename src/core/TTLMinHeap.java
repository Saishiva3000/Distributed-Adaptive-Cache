package core;

import engine.KeyValueStore;

import java.util.ArrayList;
import java.util.List;

public class TTLMinHeap<K,V> {

    private List<KeyValueStore<K,V>> heap = new ArrayList<>();

    private int parent(int i){
        return (i-1)/2;
    }

    private int left(int i){
        return 2*i+1;
    }

    private int right(int i){
        return 2*i+2;
    }

    private void swap(int i, int j){
        KeyValueStore<K,V> temp = heap.get(i);
        heap.set(i,heap.get(j));
        heap.set(j,temp);
        heap.get(i).setHeapIndex(i);
        heap.get(j).setHeapIndex(j);
    }

    private void heapUp(int index){
        int i = index;
        while(i > 0){
            if(heap.get(i).getExpiresAt() > heap.get(parent(i)).getExpiresAt()){
                break;
            }
            swap(i,parent(i));
            i = parent(i);
        }
    }

    private void heapDown(int i){
        int smallest = i;

        while(true){
            int l = left(i);
            int r = right(i);
            if(l < heap.size() && heap.get(l).getExpiresAt() < heap.get(smallest).getExpiresAt()){
                smallest = l;
            }

            if(r < heap.size() && heap.get(r).getExpiresAt() < heap.get(smallest).getExpiresAt()){
                smallest = r;
            }

            if(smallest == i){
                break;
            }
            swap(i,smallest);
            i = smallest;
        }
    }

    public void insert(KeyValueStore<K,V> keyValueStore){
        keyValueStore.setHeapIndex(heap.size());
        heap.add(keyValueStore);
        heapUp(heap.size()-1);
    }

    public KeyValueStore<K,V> peek(){
        return heap.isEmpty()? null: heap.getFirst();
    }

    public void remove(int index){
        int last = heap.size()-1 ;
        if(index != last){
            swap(index,last);
        }
        KeyValueStore<K,V> keyValueStore = heap.get(last);
        heap.remove(last);
        keyValueStore.setHeapIndex(-1);
        if(index < heap.size()){
            updateHeap(index);
        }
    }

    private void updateHeap(int index) {

        if(index> 0 && heap.get(index).getExpiresAt() < heap.get(parent(index)).getExpiresAt()){
            heapUp(index);
        }
        else {
            heapDown(index);
        }
    }

    public void poll(){
        remove(0);
    }
}
