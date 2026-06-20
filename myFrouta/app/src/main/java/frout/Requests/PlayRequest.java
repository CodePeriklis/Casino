package frout.Requests;

import java.io.Serializable;

public class PlayRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String playerId;
    private String gameName;
    private double amount;
    private int boxesToOpen;

    public PlayRequest(String playerId, String gameName, double amount) {
        this.playerId = playerId;
        this.gameName = gameName;
        this.amount = amount;
        this.boxesToOpen = 0;
    }

    public PlayRequest(String playerId, String gameName, double amount, int boxesToOpen) {
        this(playerId, gameName, amount);
        this.boxesToOpen = boxesToOpen;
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

    public int getBoxesToOpen() {
        return boxesToOpen;
    }

    public void setBoxesToOpen(int boxesToOpen) {
        this.boxesToOpen = boxesToOpen;
    }
}
