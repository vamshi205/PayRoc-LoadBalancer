import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Author: nagavamshi.dev@gmail.com
 */
//Server instance class represents single backend server that load balancer route traffic to
 class ServerInstance {
    private final String hostname;
    private final int portNumber;
    private volatile boolean healthy;

    public ServerInstance(String hostname, int portNumber) {
        this.hostname = hostname;
        this.portNumber = portNumber;
        this.healthy = false; // Initial state is DOWN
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
        return hostname + ":" + portNumber + (healthy ? " [HEALTHY]" : " [DOWN]");
    }
}
// HealthMonitor continuously checks backend servers for availability

class HealthMonitor extends Thread {
    private final List<ServerInstance> allServers;
    private final long CHECK_INTERVAL_MS = 5000;

    public HealthMonitor(List<ServerInstance> servers) {
        this.allServers = servers;
        this.setDaemon(true);
    }

    @Override
    public void run() {
        System.out.println("[HEALTH-MONITOR] Health check service started...");
        while (true) {
            for (ServerInstance server : allServers) {
                boolean reachable = checkServer(server);
                if (reachable && !server.isHealthy()) {
                    server.setHealthy(true);
                } else if (!reachable && server.isHealthy()) {
                    server.setHealthy(false);
                }
            }

            // Periodic summary only
            StringBuilder summary = new StringBuilder("[HEALTH-MONITOR] Current statuses: ");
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

    //checking server is reachable 
    private boolean checkServer(ServerInstance server) {
        try (Socket s = new Socket(server.getHostname(), server.getPortNumber())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}

public class LoadBalancer {
    private static final int LOADBALANCE_PORT = 8080;
    private final List<ServerInstance> activeServers = new ArrayList<ServerInstance>();
    private final AtomicInteger roundRobinIndex = new AtomicInteger(0);

    public LoadBalancer() {
        int[] ports = { 8081, 8082, 8083 }; //Assuming three ports
        String host = "127.0.0.1";
        System.out.println("[INFO] Initializing Load Balancer..."); 
        for (int port : ports) {
            ServerInstance server = new ServerInstance(host, port);   
            activeServers.add(server);
          //  System.out.println("  Registered: " + server);
        }
        System.out.println("\n[INFO] Running initial health check of all ports...");
        performInitialHealthCheck();

        HealthMonitor monitor = new HealthMonitor(activeServers);
        monitor.start();
    }

    private void performInitialHealthCheck() {
        for (ServerInstance server : activeServers) {
            boolean reachable = isServerReachable(server);
            if (reachable) {
                server.setHealthy(true);
                System.out.println("  [OK] " + server + " is reachable");
            } else {
                server.setHealthy(false);
                System.out.println("  [DOWN] " + server + " is unreachable");
            }
        }
        System.out.println();
    }

    private boolean isServerReachable(ServerInstance server) {
        try (Socket s = new Socket(server.getHostname(), server.getPortNumber())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
 //Round robin selection of next available healthy server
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
        System.err.println("[ERROR] All backend servers are offline!");
        return null;
    }

    public void start() throws IOException {
        System.out.println("[INFO] Load Balancer listening on port " + LOADBALANCE_PORT + "...");
        try (ServerSocket serverSocket = new ServerSocket(LOADBALANCE_PORT)) {
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[CONNECTION] Client connected: " + clientSocket.getInetAddress());
                new Thread(() -> handleClient(clientSocket)).start();
            }
        }
    }

    private void handleClient(Socket clientSocket) {
        ServerInstance targetServer = getNextServer();
        if (targetServer == null) {
            try {
                clientSocket.close();
            } catch (IOException ignored) {
            }
            return;
        }
        System.out.println("[ROUTE] Routing client to: " + targetServer);

        try (Socket backendSocket = new Socket(targetServer.getHostname(), targetServer.getPortNumber())) {
            Thread clientToBackend = new DataRelay(clientSocket.getInputStream(), backendSocket.getOutputStream());
            Thread backendToClient = new DataRelay(backendSocket.getInputStream(), clientSocket.getOutputStream());
            clientToBackend.start();
            backendToClient.start();
            clientToBackend.join();
            backendToClient.join();
        } catch (Exception e) {
            System.err.println("[ERROR] Failed to route to " + targetServer + ": " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
            } catch (IOException e) {
                //nothing to do
            }
        }
    }

    private static class DataRelay extends Thread {
        private final InputStream inputStream;
        private final OutputStream outputStream;

        public DataRelay(InputStream inputStream, OutputStream outputStream) {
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
                // Connection closed, nothing to do
            }
        }
    }

    public static void main(String[] args) throws IOException {
        new LoadBalancer().start(); //start the load balancer
    }
}
