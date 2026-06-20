package frout.Master;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import frout.WorkerConfig;

public class MasterServer {

    public static void main(String[] args) {
        // Δημιουργεί instance του Master και ξεκινάει τον server
        new MasterServer().openServer();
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
    public MasterServer() {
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
            // Δημιουργεί ServerSocket στο port 4321
            // backlog = 10 (μέγιστοι clients σε αναμονή)
            providerSocket = new ServerSocket(4321, 10);

            System.out.println("Master server running on port 4321...");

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