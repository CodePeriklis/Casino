package frout.Requests;

import java.io.Serializable;

public class AddBalanceRequest implements Serializable {

    private static final long serialVersionUID = 1L;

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