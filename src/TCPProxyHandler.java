import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class TCPProxyHandler implements Runnable {
    private final Socket clientSocket;
    private final Proxy proxy;

    TCPProxyHandler(Socket socket, Proxy proxy) {
        this.clientSocket = socket;
        this.proxy = proxy;
    }

    @Override
    public void run() {
        try {
            clientSocket.setSoTimeout(Protocol.TIMEOUT_READ);

            BufferedReader in = new BufferedReader(
                    new InputStreamReader(clientSocket.getInputStream()));

            PrintWriter out = new PrintWriter(
                    clientSocket.getOutputStream(), true
            );

            String request = in.readLine();
            if (request != null) {
                String response = proxy.processRequest(request);
                if (!response.isEmpty()) {
                    out.println(response);
                }
            }
        } catch (IOException e) {
            System.err.println("TCP handler error: " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
            } catch (IOException e) {
            }
        }
    }
}
