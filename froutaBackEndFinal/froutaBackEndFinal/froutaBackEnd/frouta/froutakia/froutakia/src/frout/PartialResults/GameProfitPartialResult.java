package frout.PartialResults;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
public class GameProfitPartialResult implements Serializable {


    private int jobId;
    private Map<String, Double> gameProfits;

    public GameProfitPartialResult(int jobId, Map<String, Double> gameProfits) {
        this.jobId = jobId;
        this.gameProfits = new HashMap<>(gameProfits);
    }

    public int getJobId() {
        return jobId;
    }

    public Map<String, Double> getGameProfits() {
        return gameProfits;
    }
}
