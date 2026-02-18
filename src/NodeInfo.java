
public class NodeInfo {
    private final String address;
    private final int port;
    private Protocol nodeProtocol;
    private boolean isProxy;

    public NodeInfo(String address, int port){
        this.address = address;
        this.port = port;
        this.nodeProtocol = null;
        this.isProxy = false;
    }

    public String getAddress(){
        return address;
    }


    public int getPort(){
        return port;
    }

    public Protocol getNodeProtocol(){
        return nodeProtocol;
    }

    public void setNodeProtocol(Protocol protocol){
        this.nodeProtocol = protocol;
    }

    public boolean isProxy(){
        return isProxy;
    }
    public void setIsProxy(boolean isProxy){
        this.isProxy = isProxy;

        if(isProxy){
            this.nodeProtocol = Protocol.TCP;
        }
    }

    public boolean isIdentified() {
        return nodeProtocol != null;
    }

    public boolean isServer(){
        return !isProxy && nodeProtocol != null;
    }

    @Override
    public String toString(){
        if(isProxy){
            return address + ":" + port + " [PROXY]";
        } else if(nodeProtocol != null){
            return address + ":" + port + " [" + nodeProtocol + "_SERVER]";
        } else {
            return address + ":" + port + " [UNKNOWN]";
        }
    }

    @Override
    public boolean equals(Object obj) {
        if(this == obj) return true;
        if(obj == null || getClass() != obj.getClass()) return false;
        NodeInfo other = (NodeInfo) obj;
        return port == other.port && address.equals(other.address);
    }

    @Override
    public int hashCode() {
        return address.hashCode() * 31 + port;
    }
}
