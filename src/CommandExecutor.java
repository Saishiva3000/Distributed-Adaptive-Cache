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

    public Object get(List<String> cmds){
        String key = cmds.get(1);
        KeyValueStore<String,String> keyValue = hashMap.getKeyValue(key);
        if(keyValue == null){
            return new ErrorReply("Not Found" + "404");
        }
        keyValue.updateLastActive();
        keyValue.incrementFrequency();
        return keyValue.getValue();
    }

    public Object del(List<String> cmds){
        String key = cmds.get(1);
        return hashMap.remove(key);
    }

    public Object set(List<String> cmds){
        String key = cmds.get(1);
        String value = cmds.get(2);

        return hashMap.put(key,value);
    }

    public Object expire(List<String> cmds){
        String key = cmds.get(1);
        KeyValueStore<String,String> keyValueStore = hashMap.getKeyValue(key);
        if(keyValueStore == null){
            return new ErrorReply("Not Found" + "404");
        }
        long expiresAt = Long.parseLong(cmds.get(2));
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
