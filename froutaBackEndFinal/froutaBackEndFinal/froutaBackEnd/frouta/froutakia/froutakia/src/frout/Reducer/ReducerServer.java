package frout.Reducer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import frout.Game;
import frout.GameProfitResult;
import frout.WorkerConfig;
import frout.Config.RuntimeConfig;

public class ReducerServer {
    private ServerSocket serverSocket;
    Socket connection = null;    // Socket για κάθε client
    private int numberOfWorkers;

    // ---------- Stats reduce ----------
    private Map<String, Double> statSums = new HashMap<>();//GIA KATHE JOBID KRATAME TO SYNOLIKO SUM
    private Map<String, Integer> statCounts = new HashMap<>(); //METRAME POSA APOTELESMATA EXOUN ERTHEI APO WORKERS

    // ---------- Search reduce ----------
    private final Map<String, List<Game>> searchResults = new HashMap<>();
    private final Map<String, Integer> searchCounts = new HashMap<>();

    //---------- Game show profit reduce----------
    private final Map<String, Map<String, Double>> gameProfitResults = new HashMap<>();
    private final Map<String, Integer> gameProfitCounts = new HashMap<>();


    public ReducerServer() {
        String filename = WorkerConfig.DEFAULT_CONFIG_PATH;
        try {
            numberOfWorkers = WorkerConfig.loadConfig(filename, true).getWorkerCount();
            System.out.println("Reducer loaded " + numberOfWorkers + " workers from config");
        } catch (IOException e) {
            throw new RuntimeException("Failed to read reducer config file: " + filename, e);
        }
    }

    public static void main(String[] args) {
        new ReducerServer().openServer();
    }

    void openServer() {
        try {
            String bindHost = RuntimeConfig.getReducerBindHost();
            int reducerPort = RuntimeConfig.getReducerPort();
            int backlog = RuntimeConfig.getReducerBacklog();

            InetAddress bindAddress = InetAddress.getByName(bindHost);

            serverSocket = new ServerSocket(reducerPort, backlog, bindAddress);

            System.out.println("Reducer running on " + bindHost + ":" + reducerPort
                    + " with backlog=" + backlog);
                    
            while (true) {
                connection = serverSocket.accept(); // Περιμένει νέο client
                // Εκτυπώνει ποιος συνδέθηκε
                System.out.println("New worker connected: " + connection.getInetAddress());
                // Δημιουργεί νέο thread για κάθε client
                Thread t = new ReducerHandler(connection,this);
                t.start();
            }
        }  catch (IOException e) {
            e.printStackTrace();
        }  finally {
            try {
                if (serverSocket != null) {
                    serverSocket.close();
                }
                } catch (IOException ioException) {
                ioException.printStackTrace();
            }
        }
    }

        //Αν δεν έχουν έρθει όλα τα αποτελέσματα -> ΠΕΡΙΜΕΝΕΙ
    private void waitForAllWorkers(String jobId, Map<String, Integer> counts, String jobKindLabel) {
        long deadline = System.currentTimeMillis()
                + Math.max(1000L, RuntimeConfig.getSocketReadTimeoutMs());
        while (!counts.containsKey(jobId) || counts.get(jobId) < numberOfWorkers) {
            long remainingMs = deadline - System.currentTimeMillis();
            if (remainingMs <= 0) {
                int received = counts.getOrDefault(jobId, 0);
                throw new IllegalStateException("Timed out waiting for "
                        + jobKindLabel + " " + jobId
                        + " partials. Received " + received + "/" + numberOfWorkers);
            }

            try {
                System.out.println("Waiting for workers to finish " + jobKindLabel + " " + jobId);
                wait(Math.min(remainingMs, 1000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for "
                        + jobKindLabel + " " + jobId, e);
            }
        }
    }

    // ================= STATS REDUCE =================
    // Προσθέτει partial αποτέλεσμα stats στο συγκεκριμένο jobId
    public synchronized void addStatResult(String jobId,double value) {


        statSums.put(jobId, statSums.getOrDefault(jobId, 0.0) + value); //pare to trexon sum gia auto to jobId kai prosthese to value

        statCounts.put(jobId, statCounts.getOrDefault(jobId, 0) + 1); // αυξανουμε κατα 1 τις φορες που εχουμε δει αυτον τον worker

        System.out.println("Received partial result for job " + jobId +
                " | current sum=" + statSums.get(jobId) +
                " | count=" + statCounts.get(jobId));

        //Αν έχουν απαντήσει ΟΛΟΙ οι workers
        if (statCounts.get(jobId) == numberOfWorkers) {

            System.out.println("All workers responded for job " + jobId);

            //Ξυπνάμε όποιον περιμένει (δηλαδή τον Master)
            notifyAll();
        }
    }


    // Επιστρέφει το τελικό stats αποτέλεσμα για ένα jobId
    public synchronized double getFinalStatResult(String jobId) {

        try {
            waitForAllWorkers(jobId, statCounts, "job");
        } catch (IllegalStateException e) {
            statSums.remove(jobId);
            statCounts.remove(jobId);
            throw e;
        }

        // Όταν ξυπνήσει, σημαίνει ότι έχουν έρθει όλα
        double result = statSums.get(jobId);

        System.out.println("Final result for job " + jobId + " = " + result);

        //ΚΑΘΑΡΙΣΜΟΣ
        statSums.remove(jobId);
        statCounts.remove(jobId);

        return result;
    }


    // ================= SEARCH REDUCE =================
    // Προσθέτει partial search result στο συγκεκριμένο search job
    public synchronized void addSearchResult(String jobId, List<Game> games) {
        List<Game> current = searchResults.getOrDefault(jobId, new ArrayList<>());
        current.addAll(games);
        searchResults.put(jobId, current);

        searchCounts.put(jobId, searchCounts.getOrDefault(jobId, 0) + 1);// αυξανουμε κατα 1 τις φορες που εχουμε δει αυτον τον worker

        System.out.println("Received search partial result for job " + jobId
                + " | games so far=" + searchResults.get(jobId).size()
                + " | count=" + searchCounts.get(jobId));

        if (searchCounts.get(jobId) == numberOfWorkers) {
            System.out.println("All workers responded for search job " + jobId);
            notifyAll();
        }
    }

    // Επιστρέφει το τελικό merged search result για ένα jobId
    public synchronized List<Game> getFinalSearchResult(String jobId) {
        try {
            waitForAllWorkers(jobId, searchCounts, "search job");
        } catch (IllegalStateException e) {
            searchResults.remove(jobId);
            searchCounts.remove(jobId);
            throw e;
        }

        List<Game> finalResult = new ArrayList<>(searchResults.getOrDefault(jobId, new ArrayList<>()));

        // Ταξινόμηση παιχιδιών με βάση το rating για καλύτερη εμφάνιση
        finalResult.sort((g1, g2) -> {
            int cmp = Double.compare(g2.getStars(), g1.getStars());
            if (cmp != 0) return cmp;
            return g1.getGameName().compareToIgnoreCase(g2.getGameName());
        });

        //ΚΑΘΑΡΙΣΜΟΣ
        searchResults.remove(jobId);
        searchCounts.remove(jobId);

        return finalResult;
    }


    // Προσθέτει partial κέρδη ανά game για το συγκεκριμένο jobId
    public synchronized void addGameProfitResult(String jobId, Map<String, Double> partialMap) {
        Map<String, Double> current =
                gameProfitResults.getOrDefault(jobId, new HashMap<>());

        for (Map.Entry<String, Double> entry : partialMap.entrySet()) {
            String gameName = entry.getKey();
            double partialProfit = entry.getValue();

            current.put(gameName, current.getOrDefault(gameName, 0.0) + partialProfit);
        }

        gameProfitResults.put(jobId, current);
        gameProfitCounts.put(jobId, gameProfitCounts.getOrDefault(jobId, 0) + 1);

        System.out.println("Received game profit partial result for job " + jobId
                + " | games so far=" + current.size()
                + " | count=" + gameProfitCounts.get(jobId));

        if (gameProfitCounts.get(jobId) == numberOfWorkers) {
            System.out.println("All workers responded for game profit job " + jobId);
            notifyAll();
        }
    }

    // Επιστρέφει το τελικό αποτέλεσμα κερδών ανά game για ένα jobId
    public synchronized GameProfitResult getFinalGameProfitResult(String jobId) {
        try {
            waitForAllWorkers(jobId, gameProfitCounts, "game profit job");
        } catch (IllegalStateException e) {
            gameProfitResults.remove(jobId);
            gameProfitCounts.remove(jobId);
            throw e;
        }

        Map<String, Double> finalMap =
                new LinkedHashMap<>(gameProfitResults.getOrDefault(jobId, new HashMap<>()));

        double totalProfit = 0.0;
        for (double value : finalMap.values()) {
            totalProfit += value;
        }

        gameProfitResults.remove(jobId);
        gameProfitCounts.remove(jobId);

        return new GameProfitResult(finalMap, totalProfit);
    }
}
