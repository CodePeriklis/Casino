package frout.Worker;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;

import frout.Game;
import frout.Player;
import frout.Requests.RandomGenRequest;
import frout.Requests.RecoveryRequest;
import frout.Sha256;
import frout.WorkerConfig;
import frout.Client.Client;

public class WorkerServer {

    //ΑΝΤΙ ΓΙΑ localhost ΘΑ ΠΡΕΠΕΙ ΝΑ ΜΠΕΙ ΤΟ IP ΤΟΥ ΥΠΟΛΟΓΙΣΤΗ ΤΟΥ SRG (αν δεν ειναι στο ίδιο PC)
    private static final String SRG_HOST = "localhost";
    private static final int SRG_PORT = 8000;

    //ΑΝΤΙ ΓΙΑ localhost ΘΑ ΠΡΕΠΕΙ ΝΑ ΜΠΕΙ ΤΟ IP ΤΟΥ ΥΠΟΛΟΓΙΣΤΗ ΤΟΥ MASTER (αν δεν ειναι στο ίδιο PC)
    private static final String MASTER_HOST = "localhost";  // Η διεύθυνση (host) του Master
    private static final int MASTER_PORT = 4321;            // Το port του Master


    // Games που διαχειρίζεται αυτός ο worker
    private final Map<String, Game> games = new HashMap<>();
    // Back up games του άλλου worker 
    private final Map<String, Game> replicatedGames = new HashMap<>();

    // Balances παικτών που ανήκουν σε αυτόν τον worker
    private final Map<String, Double> playerBalances = new HashMap<>();
    // Back up balances του άλλου worker 
    private final Map<String, Double> replicatedPlayerBalances = new HashMap<>();

    // Players που ανήκουν σε αυτόν τον worker
    private final Map<String, Player> playersById = new HashMap<>();
    // Back up playerById του άλλου worker 
    private final Map<String, Player> replicatedPlayersById = new HashMap<>();

    // Γρήγορη αναζήτηση username -> playerID για login/register
    private final Map<String, String> usernameToPlayerId = new HashMap<>();
    // Back up usernameToPlayerId του άλλου worker 
    private final Map<String, String> replicatedUsernameToPlayerId = new HashMap<>();

    private boolean isRecovered = false; 

    // Endpoint του συγκεκριμένου worker
    private final String host;
    private final int port;

    public WorkerServer(String host, int port) {
        this.host = host;
        this.port = port;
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

    public Map<String, Game> getGames() {
        return games;
    }

    public Map<String, Game> getReplicatedGames() {
        return replicatedGames;
    }

    public Map<String, Double> getPlayerBalances() {
        return playerBalances;
    }

    public Map<String, Double> getReplicatedPlayerBalances() {
        return replicatedPlayerBalances;
    }

    public Map<String, Player> getPlayersById() {
        return playersById;
    }

    public Map<String, Player> getReplicatedPlayersById() {
        return replicatedPlayersById;
    }

    public Map<String, String> getUsernameToPlayerId() {
        return usernameToPlayerId;
    }

    public Map<String, String> getReplicatedUsernameToPlayerId() {
        return replicatedUsernameToPlayerId;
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
        Thread producer = new Thread(() -> {
            while (true) {
                try {
                    Queue<Integer> buffer = game.getRandomBuffer();

                    synchronized (buffer) {
                        while (buffer.size() >= game.getBufferLimit()) {
                            buffer.wait();
                        }
                    }

                    Socket socket = new Socket(SRG_HOST, SRG_PORT);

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

        WorkerServer newWorker = new WorkerServer(host, port);

        RecoveryRequest request = new RecoveryRequest(index);

        Client masterClient = new Client(MASTER_HOST, MASTER_PORT);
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
        
        newWorker.games.putAll(recoveredData.getGames());
        newWorker.replicatedGames.putAll(recoveredData.getReplicatedGames());

        newWorker.playerBalances.putAll(recoveredData.getPlayerBalances());
        newWorker.replicatedPlayerBalances.putAll(recoveredData.getReplicatedPlayerBalances());

        newWorker.playersById.putAll(recoveredData.getPlayersById());
        newWorker.replicatedPlayersById.putAll(recoveredData.getReplicatedPlayersById());

        newWorker.usernameToPlayerId.putAll(recoveredData.getUsernameToPlayerId());
        newWorker.replicatedUsernameToPlayerId.putAll(recoveredData.getReplicatedUsernameToPlayerId());


        /*
        Ξαναξεκινάμε producers για όσα games φορτώθηκαν από recovery,
        αλλιώς τα recovered games μπορεί να έχουν άδειο random buffer.
        */
        for (Game game : newWorker.games.values()) {
            newWorker.startRandomProducer(game);
        }

        for (Game game : newWorker.replicatedGames.values()) {
            newWorker.startRandomProducer(game);
        }


        System.out.println("Recovery completed for worker " + index);
        System.out.println("Primary games recovered: " + newWorker.games.size());
        System.out.println("Replicated games recovered: " + newWorker.replicatedGames.size());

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