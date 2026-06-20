package frout.Requests;

import java.io.Serializable;

public class SearchReducerRequest implements Serializable {
    private final int jobId;

    private static final long serialVersionUID = 1L;

    public SearchReducerRequest(int jobId) {
        this.jobId = jobId;
    }

    public int getJobId() {
        return jobId;
    }
}