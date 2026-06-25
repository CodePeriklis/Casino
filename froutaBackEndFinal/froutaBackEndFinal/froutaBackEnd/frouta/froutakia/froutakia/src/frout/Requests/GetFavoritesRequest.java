package frout.Requests;

import java.io.Serializable;

public class GetFavoritesRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String playerId;
    private boolean isReplicate = false;

    public GetFavoritesRequest(String playerId) {
        this.playerId = playerId;
    }

    public String getPlayerId() {
        return playerId;
    }

    public boolean getIsReplicate() {
        return isReplicate;
    }

    public void setIsReplicate(boolean isReplicate) {
        this.isReplicate = isReplicate;
    }
}
