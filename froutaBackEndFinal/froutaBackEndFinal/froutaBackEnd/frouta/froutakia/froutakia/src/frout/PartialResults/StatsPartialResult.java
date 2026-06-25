package frout.PartialResults;

import java.io.Serializable;

public class StatsPartialResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String jobId;
    private final double value;

    public StatsPartialResult(String jobId, double value) {
        this.jobId = jobId;
        this.value = value;
    }

    public String getJobId() {
        return jobId;
    }

    public double getValue() {
        return value;
    }
}