package frout.PartialResults;


import java.io.Serializable;

public class StatsPartialResult implements Serializable {

    private int jobId;
    private double value;

    public StatsPartialResult(int jobId, double value) {
        this.jobId = jobId;
        this.value = value;
    }

    public int getJobId() {
        return jobId;
    }

    public double getValue() {
        return value;
    }
}