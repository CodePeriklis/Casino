package frout.Requests;

import java.io.Serializable;

public class GameProfitRequest implements Serializable {


    private String providerName;
    private int jobId;

    private static final long serialVersionUID = 1L;

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public GameProfitRequest(String providerName) {
        this.providerName = providerName;
    }

    public String getProviderName() {
        return providerName;
    }

    public int getJobId() {
        return jobId;
    }

    public void setJobId(int jobId) {
        this.jobId = jobId;
    }
}