package frout.Master;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import frout.WorkerConfig;
import frout.Config.RuntimeConfig;

public class MasterServer {

    private final String masterId;

    public static void main(String[] args) {
        String masterId = args.length >= 1 ? args[0] : null;
        new MasterServer(masterId).openServer();
    }

    // Socket που "ακούει" για εισερχόμενες συνδέσεις από clients (Manager)
    ServerSocket providerSocket;

    // Socket που αντιστοιχεί σε κάθε client που συνδέεται
    Socket connection = null;


    // Λίστα με τα host (IP addresses) των workers
    private static List<String> workerHosts = new ArrayList<>();

    // Λίστα με τα ports των workers
    private static List<Integer> workerPorts = new ArrayList<>();

    // Πλήθος workers (υπολογίζεται από το config file)
    private static int numberOfWorkers;

    // ===== CONSTRUCTOR =====
    public MasterServer(String masterId) {
        this.masterId = masterId;
        // Φορτώνει το config file πριν ξεκινήσει ο server
        String filename = WorkerConfig.DEFAULT_CONFIG_PATH;

        try {
            WorkerConfig cfg = WorkerConfig.loadConfig(filename, true);
            workerHosts.clear();
            workerPorts.clear();
            workerHosts.addAll(cfg.getHosts());
            workerPorts.addAll(cfg.getPorts());
            numberOfWorkers = cfg.getWorkerCount();
            
            // Εκτύπωση για επιβεβαίωση ότι διαβάστηκαν σωστά οι workers
            System.out.println("Loaded " + numberOfWorkers + " workers from config");
        } catch (IOException e) {
            throw new RuntimeException("Failed to load worker config: " + filename, e);
        }

        
    }

    

    // ===== GETTERS =====

    public static int getNumberOfWorkers() {
        return numberOfWorkers;
    }

    public static List<String> getWorkerHosts() {
        return workerHosts;
    }

    public static List<Integer> getWorkerPorts() {
        return workerPorts;
    }


    void openServer() {
        try {
            String bindHost;
            int port;
            int backlog;

            if (masterId == null || masterId.trim().isEmpty()) {
                bindHost = RuntimeConfig.getMasterBindHost();
                port = RuntimeConfig.getMasterPort();
                backlog = RuntimeConfig.getMasterBacklog();
                System.out.println("Starting default Master instance");
            } else {
                bindHost = RuntimeConfig.getMasterBindHost(masterId);
                port = RuntimeConfig.getMasterPort(masterId);
                backlog = RuntimeConfig.getMasterBacklog(masterId);
                System.out.println("Starting Master instance: " + masterId);
            }

            providerSocket = new ServerSocket(port, backlog, InetAddress.getByName(bindHost));

            System.out.println("Master server running on " + bindHost + ":" + port
                    + " with backlog=" + backlog);
            // Ο server περιμένει συνεχώς νέες συνδέσεις
            while (true) {

                // Περιμένει μέχρι να συνδεθεί κάποιος client
                connection = providerSocket.accept();

                // Εκτυπώνει ποιος client συνδέθηκε
                System.out.println("New client connected: " + connection.getInetAddress());

                // Δημιουργεί νέο thread για να εξυπηρετήσει τον client
                Thread t = new Master_Actions(connection);

                // Ξεκινάει το thread (παράλληλη εκτέλεση)
                t.start();
            }

        } catch (IOException ioException) {
            // Σε περίπτωση σφάλματος στο socket
            ioException.printStackTrace();

        } finally {
            try {
                // Κλείνει το server socket αν υπάρχει
                if (providerSocket != null) {
                    providerSocket.close();
                }
            } catch (IOException ioException) {
                ioException.printStackTrace();
            }
        }
    }
}