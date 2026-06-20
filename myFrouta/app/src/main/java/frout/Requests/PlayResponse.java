package frout.Requests;

import java.io.Serializable;
import java.util.Locale;

public class PlayResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private final boolean success;
    private final String message;
    private final int selectedIndex;
    private final double selectedMultiplier;
    private final boolean jackpot;
    private final double jackpotMultiplier;
    private final double payout;
    private final double newBalance;

    public PlayResponse(boolean success,
                        String message,
                        int selectedIndex,
                        double selectedMultiplier,
                        boolean jackpot,
                        double jackpotMultiplier,
                        double payout,
                        double newBalance) {
        this.success = success;
        this.message = message;
        this.selectedIndex = selectedIndex;
        this.selectedMultiplier = selectedMultiplier;
        this.jackpot = jackpot;
        this.jackpotMultiplier = jackpotMultiplier;
        this.payout = payout;
        this.newBalance = newBalance;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public double getSelectedMultiplier() {
        return selectedMultiplier;
    }

    public boolean isJackpot() {
        return jackpot;
    }

    public double getJackpotMultiplier() {
        return jackpotMultiplier;
    }

    public double getPayout() {
        return payout;
    }

    public double getNewBalance() {
        return newBalance;
    }

    public PlayResponse withNewBalance(double newBalance) {
        return new PlayResponse(
                success,
                message,
                selectedIndex,
                selectedMultiplier,
                jackpot,
                jackpotMultiplier,
                payout,
                newBalance
        );
    }

    @Override
    public String toString() {
        if (!success) {
            return message == null ? "PLAY_FAILED" : message;
        }

        return String.format(
                Locale.US,
                "PLAY_OK selectedIndex=%d selectedMultiplier=%.4f jackpot=%s jackpotMultiplier=%.4f payout=%.4f New Balance = %.4f",
                selectedIndex,
                selectedMultiplier,
                jackpot,
                jackpotMultiplier,
                payout,
                newBalance
        );
    }
}
