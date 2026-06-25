package frout.Requests;

import java.io.Serializable;

public class ReducerRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    // Χρησιμοποιείται από τον Master για να ζητήσει από τον Reducer
    // το τελικό stats/player profit αποτέλεσμα ενός jobId.
    private final String jobId;

    public ReducerRequest(String jobId) {
        this.jobId = jobId;
    }

    public String getJobId() {
        return jobId;
    }
}