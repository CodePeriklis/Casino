package frout;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

// Android-side copy of the backend frout.GameProfitResult.
// Same package / fields / serialVersionUID so ObjectInputStream can deserialize
// the result returned by the Master for a GameProfitRequest.
public class GameProfitResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private Map<String, Double> profitsPerGame;
    private double totalProfit;

    public GameProfitResult(Map<String, Double> profitsPerGame, double totalProfit) {
        this.profitsPerGame = new LinkedHashMap<>(profitsPerGame);
        this.totalProfit = totalProfit;
    }

    public Map<String, Double> getProfitsPerGame() {
        return profitsPerGame;
    }

    public double getTotalProfit() {
        return totalProfit;
    }
}
