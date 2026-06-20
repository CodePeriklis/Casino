package frout.Requests;

import java.io.Serializable;

public class ReplicateBetRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String playerId;
    private final String gameName;
    private final double amount;
    private final double payout;

    public ReplicateBetRequest(String playerId, String gameName, double amount, double payout) {
        this.playerId = playerId;
        this.gameName = gameName;
        this.amount = amount;
        this.payout = payout;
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

    public double getPayout() {
        return payout;
    }
}