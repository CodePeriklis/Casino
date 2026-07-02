package frout.Requests;

import java.io.Serializable;

public class GameProfitRequest implements Serializable {

    private String providerName;
    private String jobId;

    private static final long serialVersionUID = 1L;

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

    public GameProfitRequest(String providerName) {
        this.providerName = providerName;
    }

    public String getProviderName() {
        return providerName;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }
}