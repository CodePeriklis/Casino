package frout.Requests;

import java.io.Serializable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import frout.Game;
import frout.Player;

public class RecoveryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Mode {
        RECOVER_WORKER,
        GET_REPLICA_OF_OWNER,
        GET_PRIMARY_SNAPSHOT,
        APPLY_REPLICA_BUCKET
    }

    private int workerIndex;
    private int ownerIndex = -1;
    private Mode mode = Mode.RECOVER_WORKER;

    private boolean recovered = false;

    private Map<String, Game> games = new HashMap<>();
    private Map<String, Double> playerBalances = new HashMap<>();
    private Map<String, Player> playersById = new HashMap<>();
    private Map<String, String> usernameToPlayerId = new HashMap<>();

    private Map<Integer, Map<String, Game>> replicatedGamesByOwner = new HashMap<>();
    private Map<Integer, Map<String, Double>> replicatedPlayerBalancesByOwner = new HashMap<>();
    private Map<Integer, Map<String, Player>> replicatedPlayersByOwner = new HashMap<>();
    private Map<Integer, Map<String, String>> replicatedUsernameToPlayerIdByOwner = new HashMap<>();

    public RecoveryRequest(int workerIndex ){
        this.workerIndex = workerIndex;
    }

    public int getWorkerIndex() {
        return workerIndex;
    }

    public void setWorkerIndex(int workerIndex) {
        this.workerIndex = workerIndex;
    }

    public int getOwnerIndex() {
        return ownerIndex;
    }

    public void setOwnerIndex(int ownerIndex) {
        this.ownerIndex = ownerIndex;
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode == null ? Mode.RECOVER_WORKER : mode;
    }

    public Map<String, Game> getGames() {
        return games;
    }

    public void setGames(Map<String, Game> games) {
        this.games = copyMap(games);
    }

    public Map<String, Double> getPlayerBalances() {
        return playerBalances;
    }

    public void setPlayerBalances(Map<String, Double> playerBalances) {
        this.playerBalances = copyMap(playerBalances);
    }

    public Map<String, Player> getPlayersById() {
        return playersById;
    }

    public void setPlayersById(Map<String, Player> playersById) {
        this.playersById = copyMap(playersById);
    }

    public Map<String, String> getUsernameToPlayerId() {
        return usernameToPlayerId;
    }

    public void setUsernameToPlayerId(Map<String, String> usernameToPlayerId) {
        this.usernameToPlayerId = copyMap(usernameToPlayerId);
    }

    public boolean getRecovered() {
        return recovered;
    }

    public void setRecovered(boolean recovered) {
        this.recovered = recovered;
    }

    public void putReplicaBucket(
            int ownerIndex,
            Map<String, Game> games,
            Map<String, Double> playerBalances,
            Map<String, Player> playersById,
            Map<String, String> usernameToPlayerId
    ) {
        replicatedGamesByOwner.put(ownerIndex, copyMap(games));
        replicatedPlayerBalancesByOwner.put(ownerIndex, copyMap(playerBalances));
        replicatedPlayersByOwner.put(ownerIndex, copyMap(playersById));
        replicatedUsernameToPlayerIdByOwner.put(ownerIndex, copyMap(usernameToPlayerId));
    }

    public void putReplicaBucket(int ownerIndex, RecoveryRequest snapshot) {
        putReplicaBucket(
                ownerIndex,
                snapshot.getGames(),
                snapshot.getPlayerBalances(),
                snapshot.getPlayersById(),
                snapshot.getUsernameToPlayerId()
        );
    }

    public Set<Integer> getReplicaOwnerIndexes() {
        Set<Integer> ownerIndexes = new HashSet<>();
        ownerIndexes.addAll(replicatedGamesByOwner.keySet());
        ownerIndexes.addAll(replicatedPlayerBalancesByOwner.keySet());
        ownerIndexes.addAll(replicatedPlayersByOwner.keySet());
        ownerIndexes.addAll(replicatedUsernameToPlayerIdByOwner.keySet());
        return Collections.unmodifiableSet(ownerIndexes);
    }

    public Map<String, Game> getReplicatedGamesForOwner(int ownerIndex) {
        return copyMap(replicatedGamesByOwner.get(ownerIndex));
    }

    public Map<String, Double> getReplicatedPlayerBalancesForOwner(int ownerIndex) {
        return copyMap(replicatedPlayerBalancesByOwner.get(ownerIndex));
    }

    public Map<String, Player> getReplicatedPlayersByOwner(int ownerIndex) {
        return copyMap(replicatedPlayersByOwner.get(ownerIndex));
    }

    public Map<String, String> getReplicatedUsernameToPlayerIdForOwner(int ownerIndex) {
        return copyMap(replicatedUsernameToPlayerIdByOwner.get(ownerIndex));
    }

    private static <T> Map<String, T> copyMap(Map<String, T> source) {
        return source == null ? new HashMap<>() : new HashMap<>(source);
    }
}
