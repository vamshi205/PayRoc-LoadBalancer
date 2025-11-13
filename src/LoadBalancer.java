import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Author: nagavamshi.dev@gmail.com
 */
// Server instance class represents single backend server that load balancer
// route requests to
class ServerInstance {
    private final String hostname;
    private final int portNumber;
    private volatile boolean healthy;

    public ServerInstance(String hostname, int portNumber) {
        this.hostname = hostname;
        this.portNumber = portNumber;
        this.healthy = false; // Setting Initial state as down
    }

    public String getHostname() {
        return hostname;
    }

    public int getPortNumber() {
        return portNumber;
    }

    public boolean isHealthy() {
        return healthy;
    }

    public void setHealthy(boolean state) {
        healthy = state;
    }

    @Override
    public String toString() {
        return hostname + ":" + portNumber + (healthy ? " [Healthy]" : " [Down]");
    }
}
// HealthMonitor continuously checks backend servers for availability

class HealthMonitor extends Thread {
    private final List<ServerInstance> allServers;
    private final long CHECK_INTERVAL_MS = 5000; // health checker runs every 5secs to find active servers in pool

    public HealthMonitor(List<ServerInstance> servers) {
        this.allServers = servers;
        this.setDaemon(true);
    }

    @Override
    public void run() {
        System.out.println("[HealthMonitoring] Health check service started...");
        while (true) {
            for (ServerInstance server : allServers) {
                boolean reachable = checkServer(server);
                if (reachable && !server.isHealthy()) {
                    server.setHealthy(true);
                } else if (!reachable && server.isHealthy()) {
                    server.setHealthy(false);
                }
            }

            // summary only
            StringBuilder summary = new StringBuilder("[Health-Monitoring] Current statuses: ");
            for (int i = 0; i < allServers.size(); i++) {
                ServerInstance s = allServers.get(i);
                summary.append(s.toString());
                if (i < allServers.size() - 1)
                    summary.append("; ");
            }
            System.out.println(summary.toString());

            try {
                Thread.sleep(CHECK_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    // checking server is reachable
    private boolean checkServer(ServerInstance server) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(server.getHostname(), server.getPortNumber()),
                    LoadBalancer.HEALTH_CHECK_CONNECT_TIMEOUT_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}

public class LoadBalancer {
    private static final int LOADBALANCE_PORT = 8080;
    // timeouts
    public static final int HEALTH_CHECK_CONNECT_TIMEOUT_MS = 1000; // 1secs for health checks
    public static final int BACKEND_CONNECT_TIMEOUT_MS = 2000;      // 2secs when connecting to backend
    public static final int SOCKET_READ_TIMEOUT_MS = 60000;    // 60sec read timeout for proxy sockets
    private final List<ServerInstance> activeServers = new ArrayList<ServerInstance>();

    private final AtomicInteger roundRobinIndex = new AtomicInteger(0);

    public LoadBalancer() {
        int[] ports = { 8081,  8082, 8083 }; // Assuming three ports
        String host = "localhost";
        System.out.println("[Info] Initializing the Load Balancer...");
        for (int port : ports) {
            ServerInstance server = new ServerInstance(host, port);
            activeServers.add(server);
            // System.out.println(" Registered: " + server);
        }
        System.out.println("\n[Info]  initial health check of all ports num's...");
        // intal check helps in identifying active ports for first time when
        // loadbalancer starts
        performingInitialHealthCheck();

        HealthMonitor monitor = new HealthMonitor(activeServers);
        monitor.start();
    }

    private void performingInitialHealthCheck() {
        for (ServerInstance server : activeServers) {
            boolean currentStatus = isServerReachable(server);
            if (currentStatus) {
                server.setHealthy(true);
                System.out.println("  [Ok] " + server + " is reachable");
            } else {
                server.setHealthy(false);
                System.out.println("  [Down] " + server + " is unreachable");
            }
        }
        System.out.println();
    }

    private boolean isServerReachable(ServerInstance server) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(server.getHostname(), server.getPortNumber()),
                    HEALTH_CHECK_CONNECT_TIMEOUT_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    // Round robin selection of next available healthy server
    private ServerInstance getNextServer() {
        int attempts = 0;
        while (attempts < activeServers.size()) {
            int index = roundRobinIndex.getAndIncrement() % activeServers.size();
            if (roundRobinIndex.get() < 0) {
                roundRobinIndex.set(0);
                index = 0;
            }
            ServerInstance server = activeServers.get(index);
            if (server.isHealthy())
                return server;
            attempts++;
        }
        System.err.println("[Error] All backend servers are offline.....");
        return null;
    }

    public void start() throws IOException {
        System.out.println("[Info] Load Balancer listening on port num>>>" + LOADBALANCE_PORT + "....");
        try (ServerSocket serverSocket = new ServerSocket(LOADBALANCE_PORT)) {
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[Connection] Client connected: " + clientSocket.getInetAddress());
                new Thread(() -> handleClient(clientSocket)).start();
            }
        }
    }

    private void handleClient(Socket clientSocket) {
        ServerInstance targetServer = getNextServer();
        if (targetServer == null) {
            try {
                clientSocket.close();
            } catch (IOException e) {
            }
            return;
        }
        System.out.println("[Route ] Routing client to : " + targetServer);

        Socket backendSocket = null;
        try {
            // setting client read timeout to avoid blocking forever
            try {
                clientSocket.setSoTimeout(SOCKET_READ_TIMEOUT_MS);
            } catch (SocketException se) {
                // ignore if it fails
            }

            backendSocket = new Socket();
            backendSocket.connect(new InetSocketAddress(targetServer.getHostname(), targetServer.getPortNumber()),
                    BACKEND_CONNECT_TIMEOUT_MS);
            // set read timeout on backend
            try {
                backendSocket.setSoTimeout(SOCKET_READ_TIMEOUT_MS);
            } catch (SocketException se) {
                // ignore
            }

            Thread clientToBackend = new connectionHandler(clientSocket.getInputStream(), backendSocket.getOutputStream());
            Thread backendToClient = new connectionHandler(backendSocket.getInputStream(), clientSocket.getOutputStream());
            clientToBackend.start();
            backendToClient.start();
            clientToBackend.join();
            backendToClient.join();
        } catch (Exception e) {
            System.err.println("[Error] Failed to route to " + targetServer + ": " + e.getMessage());
        } finally {
            if (backendSocket != null) {
                try {
                    backendSocket.close();
                } catch (IOException e) {
                }
            }
            try {
                clientSocket.close();
            } catch (IOException e) {
                // nothing to do
            }
        }
    }

    private static class connectionHandler extends Thread {
        private final InputStream inputStream;
        private final OutputStream outputStream;

        public connectionHandler(InputStream inputStream, OutputStream outputStream) {
            this.inputStream = inputStream;
            this.outputStream = outputStream;
        }

        @Override
        public void run() {
            try {
                byte[] buffer = new byte[4096];
                int len;
                while ((len = inputStream.read(buffer)) > 0) {
                    outputStream.write(buffer, 0, len);
                    outputStream.flush();
                }
            } catch (IOException e) {
                // Connection is closed, nothing to do
            }
        }
    }

    public static void main(String[] args) throws IOException {
        new LoadBalancer().start(); // start the load balancer
    }
}
