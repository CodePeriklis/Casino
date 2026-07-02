package frout.Requests;

import java.io.Serializable;

public class PlayRequest implements Serializable {
    private final String playerId;
    private final String gameName;
    private final double amount;
    private int boxesToOpen;
    private static final long serialVersionUID = 1L;

    public PlayRequest(String playerId, String gameName, double amount) {
        this.playerId = playerId;
        this.gameName = gameName;
        this.amount = amount;
        this.boxesToOpen = 0;
    }

    public PlayRequest(String playerId, String gameName, double amount, int boxesToOpen) {
        this(playerId, gameName, amount);
        this.boxesToOpen = boxesToOpen;
    }

    public boolean isReplicate = false;
    private int replicaOwnerIndex = -1;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getGameName() {
        return gameName;
    }

    public double getAmount() {
        return amount;
    }

    public int getBoxesToOpen() {
        return boxesToOpen;
    }

    public void setBoxesToOpen(int boxesToOpen) {
        this.boxesToOpen = boxesToOpen;
    }
}
