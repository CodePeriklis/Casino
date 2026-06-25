package frout.Requests;

import java.io.Serializable;

public class SearchReducerRequest implements Serializable {
    private final String jobId;

    private static final long serialVersionUID = 1L;

    public SearchReducerRequest(String jobId) {
        this.jobId = jobId;
    }

    public String getJobId() {
        return jobId;
    }
}