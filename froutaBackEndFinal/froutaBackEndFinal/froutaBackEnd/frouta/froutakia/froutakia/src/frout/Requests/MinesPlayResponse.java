package frout.Requests;

import java.io.Serializable;

public class MinesPlayResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private final boolean success;
    private final String message;
    private final String playerId;
    private final String gameName;
    private final double betAmount;
    private final int boxesToOpen;
    private final int[] openedIndexes;
    private final double[] openedMultipliers;
    private final boolean hitMine;
    private final double finalMultiplier;
    private final double payout;
    private final double newBalance;

    public MinesPlayResponse(boolean success, String message, String playerId, String gameName,
                             double betAmount, int boxesToOpen, int[] openedIndexes,
                             double[] openedMultipliers, boolean hitMine, double finalMultiplier,
                             double payout, double newBalance) {
        this.success = success;
        this.message = message;
        this.playerId = playerId;
        this.gameName = gameName;
        this.betAmount = betAmount;
        this.boxesToOpen = boxesToOpen;
        this.openedIndexes = openedIndexes;
        this.openedMultipliers = openedMultipliers;
        this.hitMine = hitMine;
        this.finalMultiplier = finalMultiplier;
        this.payout = payout;
        this.newBalance = newBalance;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getGameName() {
        return gameName;
    }

    public double getBetAmount() {
        return betAmount;
    }

    public int getBoxesToOpen() {
        return boxesToOpen;
    }

    public int[] getOpenedIndexes() {
        return openedIndexes;
    }

    public double[] getOpenedMultipliers() {
        return openedMultipliers;
    }

    public boolean isHitMine() {
        return hitMine;
    }

    public double getFinalMultiplier() {
        return finalMultiplier;
    }

    public double getPayout() {
        return payout;
    }

    public double getNewBalance() {
        return newBalance;
    }
}
