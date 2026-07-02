package frout.Requests;

import java.io.Serializable;

public class GameProfitReducerRequest implements Serializable {

    private final String jobId;

    private static final long serialVersionUID = 1L;

    public GameProfitReducerRequest(String jobId) {
        this.jobId = jobId;
    }

    public boolean isReplicate = false;
    private int replicaOwnerIndex = -1;

    public boolean getIsReplicate() {
        return isReplicate;
    }

    public void setIsReplicate(boolean isReplicate) {
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
    }

    public String getJobId() {
        return jobId;
    }
}