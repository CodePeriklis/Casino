package frout.PartialResults;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class GameProfitPartialResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String jobId;
    private final Map<String, Double> gameProfits;

    public GameProfitPartialResult(String jobId, Map<String, Double> gameProfits) {
        this.jobId = jobId;
        this.gameProfits = new HashMap<>(gameProfits);
    }

    public String getJobId() {
        return jobId;
    }

    public Map<String, Double> getGameProfits() {
        return new HashMap<>(gameProfits);
    }
}