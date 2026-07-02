package frout.Requests;

import java.io.Serializable;

public class AddBalanceRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean isReplicate = false;
    private int replicaOwnerIndex = -1;

    public boolean getIsReplicate() {
        return isReplicate;
    }

    public void setIsReplicate(boolean isReplicate) {
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
    }

    private String playerId;
    private double tokens;

    public AddBalanceRequest(String playerId, double tokens) {
        this.playerId = playerId;
        this.tokens = tokens;
    }

    public String getPlayerId() {
        return playerId;
    }

    public double getTokens() {
        return tokens;
    }
}