package frout.Worker;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import frout.Game;
import frout.Player;
import frout.Requests.RandomGenRequest;
import frout.Requests.RecoveryRequest;
import frout.Sha256;
import frout.WorkerConfig;
import frout.Client.Client;
import frout.Config.RuntimeConfig;

public class WorkerServer {
    
    // Games που διαχειρίζεται αυτός ο worker
    private final Map<String, Game> games = new HashMap<>();
    // Back up games του άλλου worker 
    private final Map<Integer, Map<String, Game>> replicatedGamesByOwner = new HashMap<>();

    // Balances παικτών που ανήκουν σε αυτόν τον worker
    private final Map<String, Double> playerBalances = new HashMap<>();
    // Back up balances του άλλου worker 
    private final Map<Integer, Map<String, Double>> replicatedPlayerBalancesByOwner = new HashMap<>();

    // Players που ανήκουν σε αυτόν τον worker
    private final Map<String, Player> playersById = new HashMap<>();
    // Back up playerById του άλλου worker 
    private final Map<Integer, Map<String, Player>> replicatedPlayersByOwner = new HashMap<>();

    // Γρήγορη αναζήτηση username -> playerID για login/register
    private final Map<String, String> usernameToPlayerId = new HashMap<>();
    // Back up usernameToPlayerId του άλλου worker 
    private final Map<Integer, Map<String, String>> replicatedUsernameToPlayerIdByOwner = new HashMap<>();

    private final Set<Game> gamesWithRandomProducer =
            Collections.newSetFromMap(new IdentityHashMap<Game, Boolean>());

    private boolean isRecovered = false; 

    // Endpoint του συγκεκριμένου worker
    private final String host;
    private final int port;
    private final int workerIndex;

    public WorkerServer(String host, int port) {
        this(host, port, -1);
    }

    public WorkerServer(String host, int port, int workerIndex) {
        this.host = host;
        this.port = port;
        this.workerIndex = workerIndex;
    }

    public boolean getIsRecovered() {
        return isRecovered;
    }

    public void setIsRecovered(boolean isRecovered) {
        this.isRecovered = isRecovered;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public int getWorkerIndex() {
        return workerIndex;
    }

    public Map<String, Game> getGames() {
        return games;
    }

    public Map<String, Game> getReplicatedGames() {
        return flattenReplicatedBuckets(replicatedGamesByOwner);
    }

    public Map<String, Game> getReplicatedGamesForOwner(int ownerIndex) {
        return getReplicatedBucket(replicatedGamesByOwner, ownerIndex);
    }

    public Map<String, Double> getPlayerBalances() {
        return playerBalances;
    }

    public Map<String, Double> getReplicatedPlayerBalances() {
        return flattenReplicatedBuckets(replicatedPlayerBalancesByOwner);
    }

    public Map<String, Double> getReplicatedPlayerBalancesForOwner(int ownerIndex) {
        return getReplicatedBucket(replicatedPlayerBalancesByOwner, ownerIndex);
    }

    public Map<String, Player> getPlayersById() {
        return playersById;
    }

    public Map<String, Player> getReplicatedPlayersById() {
        return flattenReplicatedBuckets(replicatedPlayersByOwner);
    }

    public Map<String, Player> getReplicatedPlayersByOwner(int ownerIndex) {
        return getReplicatedBucket(replicatedPlayersByOwner, ownerIndex);
    }

    public Map<String, String> getUsernameToPlayerId() {
        return usernameToPlayerId;
    }

    public Map<String, String> getReplicatedUsernameToPlayerId() {
        return flattenReplicatedBuckets(replicatedUsernameToPlayerIdByOwner);
    }

    public Map<String, String> getReplicatedUsernameToPlayerIdForOwner(int ownerIndex) {
        return getReplicatedBucket(replicatedUsernameToPlayerIdByOwner, ownerIndex);
    }

    public void replaceReplicaBucketForOwner(
            int ownerIndex,
            Map<String, Game> games,
            Map<String, Double> playerBalances,
            Map<String, Player> playersById,
            Map<String, String> usernameToPlayerId
    ) {
        replaceReplicatedBucket(replicatedGamesByOwner, ownerIndex, games);
        replaceReplicatedBucket(replicatedPlayerBalancesByOwner, ownerIndex, playerBalances);
        replaceReplicatedBucket(replicatedPlayersByOwner, ownerIndex, playersById);
        replaceReplicatedBucket(replicatedUsernameToPlayerIdByOwner, ownerIndex, usernameToPlayerId);
    }

    public Set<Integer> getReplicaOwnerIndexes() {
        Set<Integer> ownerIndexes = new HashSet<>();
        synchronized (replicatedGamesByOwner) {
            ownerIndexes.addAll(replicatedGamesByOwner.keySet());
        }
        synchronized (replicatedPlayerBalancesByOwner) {
            ownerIndexes.addAll(replicatedPlayerBalancesByOwner.keySet());
        }
        synchronized (replicatedPlayersByOwner) {
            ownerIndexes.addAll(replicatedPlayersByOwner.keySet());
        }
        synchronized (replicatedUsernameToPlayerIdByOwner) {
            ownerIndexes.addAll(replicatedUsernameToPlayerIdByOwner.keySet());
        }
        return ownerIndexes;
    }

    private <T> Map<String, T> getReplicatedBucket(
            Map<Integer, Map<String, T>> bucketsByOwner,
            int ownerIndex
    ) {
        if (ownerIndex < 0) {
            throw new IllegalArgumentException("replicaOwnerIndex must be >= 0. Got: " + ownerIndex);
        }

        synchronized (bucketsByOwner) {
            return bucketsByOwner.computeIfAbsent(ownerIndex, ignored -> new HashMap<>());
        }
    }

    private <T> void replaceReplicatedBucket(
            Map<Integer, Map<String, T>> bucketsByOwner,
            int ownerIndex,
            Map<String, T> snapshot
    ) {
        Map<String, T> bucket = getReplicatedBucket(bucketsByOwner, ownerIndex);
        synchronized (bucket) {
            bucket.clear();
            if (snapshot != null) {
                bucket.putAll(snapshot);
            }
        }
    }

    private <T> Map<String, T> flattenReplicatedBuckets(Map<Integer, Map<String, T>> bucketsByOwner) {
        Map<String, T> flattened = new HashMap<>();

        synchronized (bucketsByOwner) {
            for (Map<String, T> bucket : bucketsByOwner.values()) {
                synchronized (bucket) {
                    flattened.putAll(bucket);
                }
            }
        }

        return flattened;
    }

    /**
     * Ξεκινά τον TCP server του worker.
     * Ο worker κάνει bind στο συγκεκριμένο host + port.
     */
    void openServer() {
        ServerSocket providerSocket = null;

        try {
            InetAddress bindAddress = InetAddress.getByName(host);

            // backlog = 10
            providerSocket = new ServerSocket(port, 10, bindAddress);

            System.out.println("Worker running on " + host + ":" + port);

            while (true) {
                Socket connection = providerSocket.accept();
                System.out.println("New master connected: " + connection.getInetAddress());

                Thread t = new Worker_Actions(connection, this);
                t.start();
            }

        } catch (IOException ioException) {
            ioException.printStackTrace();

        } finally {
            try {
                if (providerSocket != null) {
                    providerSocket.close();
                }
            } catch (IOException ioException) {
                ioException.printStackTrace();
            }
        }
    }



    /**
     * Ξεκινά producer thread για το random buffer ενός game.
     * Κάθε game έχει τον δικό του producer.
     */
    public void startRandomProducer(Game game) {
        if (game == null) {
            return;
        }

        synchronized (gamesWithRandomProducer) {
            if (!gamesWithRandomProducer.add(game)) {
                return;
            }
        }

        Thread producer = new Thread(() -> {
            while (true) {
                try {
                    Queue<Integer> buffer = game.getRandomBuffer();

                    synchronized (buffer) {
                        while (buffer.size() >= game.getBufferLimit()) {
                            buffer.wait();
                        }
                    }

                    Socket socket = new Socket(
                        RuntimeConfig.getSrgHost(),
                        RuntimeConfig.getSrgPort()
                    );
                    
                    ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
                    ObjectInputStream in = new ObjectInputStream(socket.getInputStream());

                    out.writeObject(new RandomGenRequest(game.getHashKey()));
                    out.flush();

                    int num = in.readInt();
                    String hash = in.readUTF();

                    in.close();
                    out.close();
                    socket.close();

                    String expectedHash = Sha256.sha256Hex(num + game.getHashKey());
                    if (!expectedHash.equals(hash)) {
                        continue;
                    }

                    synchronized (buffer) {
                        buffer.add(num);
                        buffer.notifyAll();
                    }

                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });

        producer.setDaemon(true);
        producer.start();
    }

    /**
     * Επιλογή worker από workerIndex.
     * Π.χ. java ... WorkerServer 0
     */
    private static WorkerServer createFromIndex(String[] args, WorkerConfig config) {
        int index;

        try {
            index = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid worker index: " + args[0], e);
        }

        if (index < 0 || index >= config.getWorkerCount()) {
            throw new IllegalArgumentException("Worker index out of range: " + index);
        }

        String host = config.getHostAt(index);
        int port = config.getPortAt(index);

        System.out.println("Selected worker [" + index + "] -> " + host + ":" + port);

        WorkerServer newWorker = new WorkerServer(host, port, index);

        RecoveryRequest request = new RecoveryRequest(index);

        Client masterClient = new Client(
            RuntimeConfig.getMasterEntryHost(),
            RuntimeConfig.getMasterEntryPort()
        );
        Object masterResponse = masterClient.sendAndReceive(request);

        /*
        Αν ο Master δεν τρέχει ακόμα, αυτό μάλλον είναι αρχικό startup.
        Άρα ο worker ξεκινάει άδειος.

        Αν θες να δοκιμάσεις recovery μετά από πτώση worker,
        τότε ο Master πρέπει ήδη να τρέχει.
    */
    if (masterResponse == null) {
        System.out.println("Master is not available for recovery.");
        System.out.println("Starting worker with empty memory.");
        newWorker.setIsRecovered(true);
        return newWorker;
    }

        if ("RECOVERY_FAILED".equals(masterResponse)) {
            System.out.println("Something went wrong while recovering data.");
            System.out.println("FAILED TO START WORKER");
            newWorker.setIsRecovered(false);
            return newWorker;
        }

        if (!(masterResponse instanceof RecoveryRequest)) {
            System.out.println("Invalid recovery response from Master: " + masterResponse);
            System.out.println("FAILED TO START WORKER");
            newWorker.setIsRecovered(false);
            return newWorker;
        }

        RecoveryRequest recoveredData = (RecoveryRequest) masterResponse;

        if (!recoveredData.getRecovered()) {
            System.out.println("Recovery response was marked as failed by Master.");
            System.out.println("FAILED TO START WORKER");
            newWorker.setIsRecovered(false);
            return newWorker;
        }

        newWorker.games.putAll(recoveredData.getGames());
        newWorker.playerBalances.putAll(recoveredData.getPlayerBalances());
        newWorker.playersById.putAll(recoveredData.getPlayersById());
        newWorker.usernameToPlayerId.putAll(recoveredData.getUsernameToPlayerId());

        int recoveredReplicaOwnerCount = 0;
        int recoveredReplicaGameCount = 0;

        for (int ownerIndex : recoveredData.getReplicaOwnerIndexes()) {
            Map<String, Game> ownerGames =
                    recoveredData.getReplicatedGamesForOwner(ownerIndex);
            Map<String, Double> ownerPlayerBalances =
                    recoveredData.getReplicatedPlayerBalancesForOwner(ownerIndex);
            Map<String, Player> ownerPlayers =
                    recoveredData.getReplicatedPlayersByOwner(ownerIndex);
            Map<String, String> ownerUsernames =
                    recoveredData.getReplicatedUsernameToPlayerIdForOwner(ownerIndex);

            newWorker.replaceReplicaBucketForOwner(
                    ownerIndex,
                    ownerGames,
                    ownerPlayerBalances,
                    ownerPlayers,
                    ownerUsernames
            );

            recoveredReplicaOwnerCount++;
            recoveredReplicaGameCount += ownerGames.size();

            for (Game game : ownerGames.values()) {
                newWorker.startRandomProducer(game);
            }

            System.out.println("Replica bucket recovered for owner " + ownerIndex
                    + " games=" + ownerGames.size()
                    + " balances=" + ownerPlayerBalances.size());
        }


        /*
        Ξαναξεκινάμε producers για όσα games φορτώθηκαν από recovery,
        αλλιώς τα recovered games μπορεί να έχουν άδειο random buffer.
        */
        for (Game game : newWorker.games.values()) {
            newWorker.startRandomProducer(game);
        }

        System.out.println("Recovery completed for worker " + index);
        System.out.println("Primary games recovered: " + newWorker.games.size());
        System.out.println("Replica buckets recovered: " + recoveredReplicaOwnerCount);
        System.out.println("Replicated games recovered: " + recoveredReplicaGameCount);

        newWorker.setIsRecovered(true);
        

        return newWorker; 
    }



    public static void main(String[] args) {
        WorkerConfig config;

        try {
            config = WorkerConfig.loadConfig(WorkerConfig.DEFAULT_CONFIG_PATH, true);
        } catch (IOException e) {
            throw new RuntimeException(
                    "Failed to load worker config: " + WorkerConfig.DEFAULT_CONFIG_PATH, e);
        }


        try {
            WorkerServer worker;

            if (args.length == 1) {
                worker = createFromIndex(args, config);
            }
            else {
                System.out.println("Invalid arguments. Check config.txt file.\n");
                System.out.println("Enter the worker index.");
                System.out.println("Example: java ... WorkerServer 0");
                return;
            }

            if(worker.getIsRecovered()){
                worker.openServer();
            }

        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
        }
    }
}
