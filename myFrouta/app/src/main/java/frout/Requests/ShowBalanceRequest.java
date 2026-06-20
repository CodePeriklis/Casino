package frout.Requests;

import java.io.Serializable;

public class ShowBalanceRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String playerId;

    public ShowBalanceRequest(String playerId) {
        this.playerId = playerId;
    }

    public String getPlayerId() {
        return playerId;
    }
}