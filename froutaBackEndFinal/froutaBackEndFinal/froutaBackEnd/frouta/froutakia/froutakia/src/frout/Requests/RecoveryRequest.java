package frout.Requests;

import java.io.Serializable;

import java.util.HashMap;
import java.util.Map;
import frout.Game;
import frout.Player;

public class RecoveryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private int workerIndex;

    private boolean recovered = false;
    private boolean halfRecovered = false;

    private Map<String, Game> games = new HashMap<>();
    private Map<String, Game> replicatedGames = new HashMap<>();

    private Map<String, Double> playerBalances = new HashMap<>();
    private Map<String, Double> replicatedPlayerBalances = new HashMap<>();

    private Map<String, Player> playersById = new HashMap<>();
    private Map<String, Player> replicatedPlayersById = new HashMap<>();

    private Map<String, String> usernameToPlayerId = new HashMap<>();
    private Map<String, String> replicatedUsernameToPlayerId = new HashMap<>();

    public RecoveryRequest(int workerIndex ){
        this.workerIndex = workerIndex;
    }

    public int getWorkerIndex() {
        return workerIndex;
    }

    public void setWorkerIndex(int workerIndex) {
        this.workerIndex = workerIndex;
    }

    

    public Map<String, Game> getGames() {
        return games;
    }

    public void setGames(Map<String, Game> games) {
        this.games = games;
    }

    public Map<String, Game> getReplicatedGames() {
        return replicatedGames;
    }

    public void setReplicatedGames(Map<String, Game> replicatedGames) {
        this.replicatedGames = replicatedGames;
    }

    public Map<String, Double> getPlayerBalances() {
        return playerBalances;
    }

    public void setPlayerBalances(Map<String, Double> playerBalances) {
        this.playerBalances = playerBalances;
    }

    public Map<String, Double> getReplicatedPlayerBalances() {
        return replicatedPlayerBalances;
    }

    public void setReplicatedPlayerBalances(Map<String, Double> replicatedPlayerBalances) {
        this.replicatedPlayerBalances = replicatedPlayerBalances;
    }

    public Map<String, Player> getPlayersById() {
        return playersById;
    }

    public void setPlayersById(Map<String, Player> playersById) {
        this.playersById = playersById;
    }

    public Map<String, Player> getReplicatedPlayersById() {
        return replicatedPlayersById;
    }

    public void setReplicatedPlayersById(Map<String, Player> replicatedPlayersById) {
        this.replicatedPlayersById = replicatedPlayersById;
    }

    public Map<String, String> getUsernameToPlayerId() {
        return usernameToPlayerId;
    }

    public void setUsernameToPlayerId(Map<String, String> usernameToPlayerId) {
        this.usernameToPlayerId = usernameToPlayerId;
    }

    public Map<String, String> getReplicatedUsernameToPlayerId() {
        return replicatedUsernameToPlayerId;
    }

    public void setReplicatedUsernameToPlayerId(Map<String, String> replicatedUsernameToPlayerId) {
        this.replicatedUsernameToPlayerId = replicatedUsernameToPlayerId;
    }

    public boolean getRecovered() {
        return recovered;
    }

    public void setRecovered(boolean recovered) {
        this.recovered = recovered;
    }

    public boolean getHalfRecovered() {
        return halfRecovered;
    }

    public void setHalfRecovered(boolean halfRecovered) {
        this.halfRecovered = halfRecovered;
    }

    
}
