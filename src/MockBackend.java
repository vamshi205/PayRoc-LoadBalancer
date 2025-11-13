import java.io.*;
import java.net.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class MockBackend {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("[Error] Port is  required");
            return;
        }
        int port = Integer.parseInt(args[0]);
        try (ServerSocket ss = new ServerSocket(port)) {
            System.out.println("[Info] MockBackend listening on port num " + port);
            while (true) {
                Socket client = ss.accept();
                new Thread(() -> handleClient(client, port)).start();
            }
        }
    }

    private static void handleClient(Socket client, int port) {
        try (
                BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
                PrintWriter out = new PrintWriter(client.getOutputStream(), true)) {
            String firstLine = in.readLine();
            if (firstLine != null) {
                String ts = LocalDateTime.now().format(TIME_FORMAT);
                System.out.println("[" + port + "] [" + ts + "] " + firstLine);
                out.println("[Server:" + port + "] Ok");
            }
            
        } catch (IOException e) {
            System.out.println("[" + port + "] Client is disconnected");
        }
    }
}
