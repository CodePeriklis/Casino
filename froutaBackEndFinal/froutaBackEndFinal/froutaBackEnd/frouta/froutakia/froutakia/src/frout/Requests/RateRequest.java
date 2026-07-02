package frout.Requests;

import java.io.Serializable;

public class RateRequest implements Serializable {

    private final String playerId;
    private final String gameName;
    private final int rating;

    private static final long serialVersionUID = 1L;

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

    public RateRequest(String playerId, String gameName, int rating) {
        this.playerId = playerId;
        this.gameName = gameName;
        this.rating = rating;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getGameName() {
        return gameName;
    }

    public int getRating() {
        return rating;
    }

    @Override
    public String toString() {
        return "RateRequest{" +
                "playerId='" + playerId + '\'' +
                ", gameName='" + gameName + '\'' +
                ", rating=" + rating +
                '}';
    }
}