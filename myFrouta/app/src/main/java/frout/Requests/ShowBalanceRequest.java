package frout.Requests;

import java.io.Serializable;

public class ShowBalanceRequest implements Serializable {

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

    private final String playerId;

    public ShowBalanceRequest(String playerId) {
        this.playerId = playerId;
    }

    public String getPlayerId() {
        return playerId;
    }
}