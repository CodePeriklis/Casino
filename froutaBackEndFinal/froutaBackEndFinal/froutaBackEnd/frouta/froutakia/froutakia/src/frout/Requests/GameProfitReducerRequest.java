package frout.Requests;

import java.io.Serializable;

public class GameProfitReducerRequest implements Serializable {

    private final String jobId;

    private static final long serialVersionUID = 1L;

    public GameProfitReducerRequest(String jobId) {
        this.jobId = jobId;
    }

    public boolean isReplicate = false;

    public boolean getIsReplicate() {
        return isReplicate;
    }

    public void setIsReplicate(boolean isReplicate) {
        this.isReplicate = isReplicate;
    }

    public String getJobId() {
        return jobId;
    }
}