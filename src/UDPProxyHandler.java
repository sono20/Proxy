import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;

public class UDPProxyHandler implements Runnable{
    private final DatagramPacket packet;
    private final DatagramSocket socket;
    private final Proxy proxy;

    public UDPProxyHandler(DatagramPacket packet, DatagramSocket socket, Proxy proxy){
        this.packet = packet;
        this.socket = socket;
        this.proxy = proxy;
    }

    @Override
    public void run() {
        try {
            String request = new String(
                    packet.getData(),
                    0,
                    packet.getLength()
            ).trim();

            String response = proxy.processRequest(request);

            if (!response.isEmpty()) {
                byte[] responseData = (response + "\n").getBytes();
                DatagramPacket responsePacket = new DatagramPacket(
                        responseData,
                        responseData.length,
                        packet.getAddress(),
                        packet.getPort()
                );
                socket.send(responsePacket);
            }
        }catch (IOException e){
            System.err.println("UDP handler error: " + e.getMessage());
        }
    }
}
