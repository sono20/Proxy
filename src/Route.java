import java.util.*;

public class Route {

    private final Map<String, NodeInfo> keyToNode;
    private final List<NodeInfo> nodes;
    public Route() {
        this.keyToNode = new HashMap<>();
        this.nodes = new ArrayList<>();
    }

    public void addNode(NodeInfo node){
        if (!nodes.contains(node)){
            nodes.add(node);
        }
    }

    public List<NodeInfo> getAllNodes(){
        return new ArrayList<>(nodes);
    }

    public void registerKey(String keyName, NodeInfo node){
        keyToNode.put(keyName, node);
    }

    public NodeInfo getNodeForKey(String keyName){
        return keyToNode.get(keyName);
    }

    public Set<String> getAllKeys(){
        return new HashSet<>(keyToNode.keySet());
    }

    public boolean hasKey(String keyName){
        return keyToNode.containsKey(keyName);
    }

    public void removeKey(String keyName) {
        keyToNode.remove(keyName);
    }

    public void clear(){
        keyToNode.clear();
        nodes.clear();
    }
}
