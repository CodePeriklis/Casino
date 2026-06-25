package frout;

import java.io.Serializable;

public class Bet implements Serializable {

    private static final long serialVersionUID = 1L;

    private String playerId;
    private String gameName;
    private double amount;
    private double payout;

    public Bet(String playerId, String gameName, double amount, double payout) {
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