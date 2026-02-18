import java.io.*;
import java.net.*;
import java.util.*;
import java.net.SocketTimeoutException;

public class Proxy {

    private final int port;
    private final Route route;
    private ServerSocket tcpSocket;
    private DatagramSocket udpSocket;
    private volatile boolean running;

    public Proxy(int port) {
        this.port = port;
        this.route = new Route();
        this.running = true;
    }

    public static void main(String[] args) {
        if(args.length < 4) {
            System.err.println("Usage: java Proxy -port <port> -server <address> <port> [-server <address> <port>]...");
            System.exit(1);
        }

        int proxyPort = 0;
        List<String> serverList = new ArrayList<String>();

        try {
            for(int i = 0; i < args.length; i++) {
                if(args[i].equals("-port") && i + 1 < args.length) {
                    proxyPort = Integer.parseInt(args[i + 1]);
                    i++;
                } else if(args[i].equals("-server") && i + 2 < args.length) {
                    serverList.add(args[i + 1]);
                    serverList.add(args[i + 2]);
                    i += 2;
                }
            }
        } catch(NumberFormatException ex) {
            System.err.println("Error: Invalid port number");
            System.exit(1);
        }

        if(proxyPort == 0 || serverList.isEmpty()) {
            System.err.println("Error: Missing required parameters");
            System.exit(1);
        }

        Proxy proxy = new Proxy(proxyPort);

        for(int i = 0; i < serverList.size(); i += 2) {
            String addr = serverList.get(i);
            int nodePort = Integer.parseInt(serverList.get(i + 1));
            NodeInfo node = new NodeInfo(addr, nodePort);
            proxy.route.addNode(node);
        }

        proxy.start();
    }

    private void start() {
        System.out.println("Proxy ready on port " + port);
        openSockets();
        identifyNodes();
        collectKeys();
        startListeners();
    }

    private void startListeners() {
        Thread tcpThread = new Thread(new Runnable() {
            public void run() {
                try {
                    tcpSocket.setSoTimeout(1000);
                } catch(IOException ex) {
                    System.err.println("Cannot set TCP timeout: " + ex.getMessage());
                }

                while(running) {
                    try {
                        Socket clientSock = tcpSocket.accept();
                        new Thread(new TCPProxyHandler(clientSock, Proxy.this)).start();
                    } catch(SocketTimeoutException ste) {
                    } catch(IOException ex) {
                        if(running) {
                            System.err.println("TCP accept error: " + ex.getMessage());
                        }
                    }
                }
            }
        });
        tcpThread.start();

        Thread udpThread = new Thread(new Runnable() {
            public void run() {
                try {
                    udpSocket.setSoTimeout(1000);
                } catch(SocketException ex) {
                    System.err.println("Cannot set UDP timeout: " + ex.getMessage());
                }

                while(running) {
                    try {
                        byte[] buf = new byte[Protocol.BUFFER_SIZE];
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        udpSocket.receive(pkt);
                        new Thread(new UDPProxyHandler(pkt, udpSocket, Proxy.this)).start();
                    } catch(SocketTimeoutException ste) {
                    } catch(IOException ex) {
                        if(running) {
                            System.err.println("UDP receive error: " + ex.getMessage());
                        }
                    }
                }
            }
        });
        udpThread.start();
    }

    public String processRequest(String request) {
        if(request == null || request.trim().isEmpty()) {
            return "NA";
        }

        String[] tokens = request.trim().split("\\s+");
        if(tokens.length == 0) {
            return "NA";
        }

        if("PROXY".equals(tokens[0])) {
            return handleProxyProtocol(request, tokens);
        }

        if("GET".equals(tokens[0])) {
            if(tokens.length >= 2 && "NAMES".equals(tokens[1])) {
                return handleGetNames();
            } else if(tokens.length >= 3 && "VALUE".equals(tokens[1])) {
                return handleGetValue(tokens[2]);
            }
        } else if("SET".equals(tokens[0]) && tokens.length >= 3) {
            return handleSet(tokens[1], tokens[2]);
        } else if("QUIT".equals(tokens[0])) {
            handleQuit();
            return "";
        }

        return "NA";
    }

    private String handleGetValue(String keyName) {
        NodeInfo node = route.getNodeForKey(keyName);
        if(node == null) {
            return "NA";
        }

        String cmd = "GET VALUE " + keyName;
        if(node.isProxy()) {
            cmd = Protocol.ROUTE_COMMAND + cmd;
        }

        String reply = sendToNode(node, cmd);
        return reply != null ? reply : "NA";
    }

    private String handleSet(String keyName, String value) {
        NodeInfo node = route.getNodeForKey(keyName);
        if(node == null) {
            return "NA";
        }

        String cmd = "SET " + keyName + " " + value;
        if(node.isProxy()) {
            cmd = Protocol.ROUTE_COMMAND + cmd;
        }

        String reply = sendToNode(node, cmd);
        return reply != null ? reply : "NA";
    }

    private String handleGetNames() {
        Set<String> keys = route.getAllKeys();
        if(keys.isEmpty()) {
            return "OK 0";
        }

        StringBuilder result = new StringBuilder();
        result.append("OK");
        result.append(" ");
        result.append(keys.size());
        for(String key : keys) {
            result.append(" ");
            result.append(key);
        }
        return result.toString();
    }

    private String handleProxyProtocol(String request, String[] tokens) {
        if(tokens.length < 2) {
            return "NA";
        }

        if("INFO".equals(tokens[1])) {
            return Protocol.PROXY_ACK;
        } else if("GET".equals(tokens[1]) && tokens.length >= 3 && "NAMES".equals(tokens[2])) {
            return handleGetNames();
        } else if("FORWARD".equals(tokens[1]) && tokens.length >= 3) {
            int startIdx = request.indexOf("FORWARD") + 8;
            String originalCmd = request.substring(startIdx).trim();
            return processRequest(originalCmd);
        }

        return "NA";
    }

    private void handleQuit() {
        running = false;

        for(NodeInfo node : route.getAllNodes()) {
            if(node.isIdentified()) {
                String cmd = node.isProxy() ? Protocol.ROUTE_COMMAND + "QUIT" : "QUIT";
                sendToNode(node, cmd);
            }
        }

        try {
            Thread.sleep(500);
        } catch(InterruptedException ex) {}

        try {
            if(tcpSocket != null && !tcpSocket.isClosed()) {
                tcpSocket.close();
            }
            if(udpSocket != null && !udpSocket.isClosed()) {
                udpSocket.close();
            }
        } catch(IOException ex) {}

        System.exit(0);
    }

    private String sendToNode(NodeInfo node, String cmd) {
        if(node.getNodeProtocol() == Protocol.TCP || node.isProxy()) {
            return sendTCP(node, cmd);
        } else if(node.getNodeProtocol() == Protocol.UDP) {
            return sendUDP(node, cmd);
        }
        return "NA";
    }

    private String sendTCP(NodeInfo node, String cmd) {
        Socket sock = null;
        try {
            sock = new Socket(node.getAddress(), node.getPort());
            sock.setSoTimeout(Protocol.TIMEOUT_READ);

            PrintWriter writer = new PrintWriter(sock.getOutputStream(), true);
            BufferedReader reader = new BufferedReader(new InputStreamReader(sock.getInputStream()));

            writer.println(cmd);
            return reader.readLine();
        } catch(IOException ex) {
            System.err.println("TCP error: " + ex.getMessage());
            return "NA";
        } finally {
            if(sock != null) {
                try { sock.close(); } catch(IOException ex) {}
            }
        }
    }

    private String sendUDP(NodeInfo node, String cmd) {
        DatagramSocket sock = null;
        try {
            sock = new DatagramSocket();
            sock.setSoTimeout(Protocol.TIMEOUT_READ);

            byte[] sendBuffer = (cmd + " ").getBytes();
            InetAddress addr = InetAddress.getByName(node.getAddress());
            DatagramPacket sendPkt = new DatagramPacket(sendBuffer, sendBuffer.length, addr, node.getPort());
            sock.send(sendPkt);

            byte[] recvBuffer = new byte[Protocol.BUFFER_SIZE];
            DatagramPacket recvPkt = new DatagramPacket(recvBuffer, recvBuffer.length);
            sock.receive(recvPkt);

            return new String(recvPkt.getData(), 0, recvPkt.getLength()).trim();
        } catch(IOException ex) {
            System.err.println("UDP error: " + ex.getMessage());
            return "NA";
        } finally {
            if(sock != null) {
                sock.close();
            }
        }
    }

    private void collectKeys() {
        for(NodeInfo node : route.getAllNodes()) {
            if(!node.isIdentified()) {
                continue;
            }

            String reply = null;

            if(node.isProxy()) {
                reply = sendToNode(node, Protocol.REQUEST_KEYS);
            } else {
                reply = sendToNode(node, "GET NAMES");
            }

            if(reply != null && reply.startsWith("OK")) {
                extractKeys(reply, node);
            }
        }
    }

    private void extractKeys(String reply, NodeInfo node) {
        try {
            String[] tokens = reply.split("\\s+");
            if(tokens.length < 2) return;

            int keyCount = Integer.parseInt(tokens[1]);
            for(int i = 0; i < keyCount && (2 + i) < tokens.length; i++) {
                String keyName = tokens[2 + i];
                route.registerKey(keyName, node);
                System.out.println("  Key registered: " + keyName + " at " + node);
            }
        } catch(Exception ex) {
            System.err.println("Error parsing keys: " + ex.getMessage());
        }
    }

    private void openSockets() {
        try {
            tcpSocket = new ServerSocket(port);
            udpSocket = new DatagramSocket(port);
        } catch(IOException ex) {
            System.err.println("Failed to open sockets: " + ex.getMessage());
            System.exit(1);
        }
    }

    private void identifyNodes() {
        for(NodeInfo node : route.getAllNodes()) {
            if(checkProxy(node)) {
                node.setIsProxy(true);
                System.out.println("  Proxy detected: " + node.getAddress() + ":" + node.getPort());
            } else if(checkTCP(node)) {
                node.setNodeProtocol(Protocol.TCP);
                System.out.println("  TCP Server: " + node.getAddress() + ":" + node.getPort());
            } else if(checkUDP(node)) {
                node.setNodeProtocol(Protocol.UDP);
                System.out.println("  UDP Server: " + node.getAddress() + ":" + node.getPort());
            } else {
                System.err.println("  Unreachable: " + node.getAddress() + ":" + node.getPort());
            }
        }
    }

    private boolean checkProxy(NodeInfo node) {
        Socket sock = null;
        try {
            sock = new Socket();
            InetSocketAddress addr = new InetSocketAddress(node.getAddress(), node.getPort());
            sock.connect(addr, Protocol.TIMEOUT_CONNECT);
            sock.setSoTimeout(Protocol.TIMEOUT_READ);

            PrintWriter writer = new PrintWriter(sock.getOutputStream(), true);
            BufferedReader reader = new BufferedReader(new InputStreamReader(sock.getInputStream()));

            writer.println(Protocol.CHECK_IF_PROXY);
            String reply = reader.readLine();

            return reply != null && reply.equals(Protocol.PROXY_ACK);
        } catch(IOException ex) {
            return false;
        } finally {
            if(sock != null) {
                try { sock.close(); } catch(IOException ex) {}
            }
        }
    }

    private boolean checkTCP(NodeInfo node) {
        Socket sock = null;
        try {
            sock = new Socket();
            InetSocketAddress addr = new InetSocketAddress(node.getAddress(), node.getPort());
            sock.connect(addr, Protocol.TIMEOUT_CONNECT);
            sock.setSoTimeout(Protocol.TIMEOUT_READ);

            PrintWriter writer = new PrintWriter(sock.getOutputStream(), true);
            BufferedReader reader = new BufferedReader(new InputStreamReader(sock.getInputStream()));

            writer.println("GET NAMES");
            String reply = reader.readLine();

            return reply != null && reply.startsWith("OK");
        } catch(IOException ex) {
            return false;
        } finally {
            if(sock != null) {
                try { sock.close(); } catch(IOException ex) {}
            }
        }
    }

    private boolean checkUDP(NodeInfo node) {
        DatagramSocket sock = null;
        try {
            sock = new DatagramSocket();
            sock.setSoTimeout(Protocol.TIMEOUT_READ);

            byte[] sendBuffer = "GET NAMES ".getBytes();
            InetAddress addr = InetAddress.getByName(node.getAddress());
            DatagramPacket sendPkt = new DatagramPacket(sendBuffer, sendBuffer.length, addr, node.getPort());
            sock.send(sendPkt);

            byte[] recvBuffer = new byte[Protocol.BUFFER_SIZE];
            DatagramPacket recvPkt = new DatagramPacket(recvBuffer, recvBuffer.length);
            sock.receive(recvPkt);

            String reply = new String(recvPkt.getData(), 0, recvPkt.getLength()).trim();
            return reply.startsWith("OK");
        } catch(IOException ex) {
            return false;
        } finally {
            if(sock != null) {
                sock.close();
            }
        }
    }

    public Route getRoute() {
        return route;
    }
}
