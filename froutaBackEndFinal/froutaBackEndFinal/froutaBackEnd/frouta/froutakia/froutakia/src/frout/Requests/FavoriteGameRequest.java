package frout.Requests;

import java.io.Serializable;

public class FavoriteGameRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String playerId;
    private final String gameName;
    private final boolean favorite;
    private boolean isReplicate = false;
    private int replicaOwnerIndex = -1;

    public FavoriteGameRequest(String playerId, String gameName, boolean favorite) {
        this.playerId = playerId;
        this.gameName = normalize(gameName);
        this.favorite = favorite;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getGameName() {
        return gameName;
    }

    public boolean shouldBeFavorite() {
        return favorite;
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

    private String normalize(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
