package frout.Requests;

import java.io.Serializable;

/**
 * Read-only request: "what rating did this player give this game?"
 * Used by the review dialog to pre-fill the stars with the player's previous rating.
 * Routed by gameName exactly like RateRequest (primary worker + replica fallback).
 */
public class GetPlayerRatingRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean isReplicate = false;
    private int replicaOwnerIndex = -1;

    private String playerId;
    private String gameName;

    public GetPlayerRatingRequest(String playerId, String gameName) {
        this.playerId = playerId;
        this.gameName = gameName;
    }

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

    public String getPlayerId() {
        return playerId;
    }

    public String getGameName() {
        return gameName;
    }
}
