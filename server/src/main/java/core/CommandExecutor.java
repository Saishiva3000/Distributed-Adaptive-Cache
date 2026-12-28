package core;

import engine.IncrementalHashMap;
import engine.KeyValueStore;
import engine.TTLMinHeap;
import protocol.ErrorReply;

import java.util.List;

public class CommandExecutor {

    private IncrementalHashMap<String,String> hashMap = server.hashMap;
    private TTLMinHeap<String,String> TTLHeap = server.ttlHeap;

    public Object execute(List<String> command){
        if(command.isEmpty()){
            return new ErrorReply("ERR empty command");
        }
        String operation = command.get(0).toLowerCase();

        return switch (operation){
            case "get" -> wrongArgs(command, 2) ? argError(operation) : get(command);
            case "set" -> wrongArgs(command, 3) ? argError(operation) : set(command);
            case "del" -> wrongArgs(command, 2) ? argError(operation) : del(command);
            case "expire" -> wrongArgs(command,3) ? argError(operation): expire(command);
            default -> new ErrorReply("ERR unknown command '" + command.get(0) + "'");
        };
    }

    private static boolean wrongArgs(List<String> command, int expected){
        return command.size() != expected;
    }

    private static ErrorReply argError(String operation){
        return new ErrorReply("ERR wrong number of arguments for '" + operation + "'");
    }

    // Looks up a key, dropping it first if its TTL has already passed.
    private KeyValueStore<String,String> find(String key){
        KeyValueStore<String,String> keyValue = hashMap.getKeyValue(key);
        if(keyValue != null && keyValue.getHeapIndex() != -1 && keyValue.getExpiresAt() <= KeyValueStore.now()){
            server.removeEntry(keyValue);
            return null;
        }
        return keyValue;
    }

    public Object get(List<String> cmds){
        KeyValueStore<String,String> keyValue = find(cmds.get(1));
        if(keyValue == null){
            return null;
        }
        server.policy.onAccess(keyValue);
        return keyValue.getValue();
    }

    public Object del(List<String> cmds){
        KeyValueStore<String,String> keyValue = find(cmds.get(1));
        if(keyValue == null){
            return 0;
        }
        server.removeEntry(keyValue);
        return 1;
    }

    public Object set(List<String> cmds){
        String key = cmds.get(1);
        String value = cmds.get(2);

        KeyValueStore<String,String> keyValue = find(key);
        if(keyValue != null){
            server.usedMemory -= keyValue.sizeOf();
        }
        Integer result = hashMap.put(key,value);
        keyValue = hashMap.getKeyValue(key);
        server.usedMemory += keyValue.sizeOf();
        server.policy.onAccess(keyValue);
        return result;
    }

    public Object expire(List<String> cmds){
        long expiresAt;
        try {
            long millis = Math.multiplyExact(Long.parseLong(cmds.get(2)), 1000L);
            expiresAt = Math.addExact(KeyValueStore.now(), millis);
        } catch (NumberFormatException | ArithmeticException e) {
            return new ErrorReply("ERR invalid expire time");
        }
        KeyValueStore<String,String> keyValueStore = find(cmds.get(1));
        if(keyValueStore == null){
            return null;
        }
        if(keyValueStore.getHeapIndex() != -1){
            TTLHeap.remove(keyValueStore.getHeapIndex());
        }
        keyValueStore.setExpiresAt(expiresAt);
        TTLHeap.insert(keyValueStore);
        return keyValueStore.getValue();
    }

    public IncrementalHashMap<String, String> getHashMap() {
        return hashMap;
    }

    public TTLMinHeap<String, String> getTTLHeap() {
        return TTLHeap;
    }

}
