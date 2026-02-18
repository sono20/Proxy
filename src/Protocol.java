public enum Protocol {
    TCP, UDP;

    public static final String CHECK_IF_PROXY = "PROXY INFO";
    public static final String PROXY_ACK = "OK PROXY";
    public static final String REQUEST_KEYS = "PROXY GET NAMES";
    public static final String ROUTE_COMMAND = "PROXY FORWARD ";

    public static final int TIMEOUT_CONNECT = 1500;
    public static final int TIMEOUT_READ = 3000;
    public static final int BUFFER_SIZE = 512;
}
