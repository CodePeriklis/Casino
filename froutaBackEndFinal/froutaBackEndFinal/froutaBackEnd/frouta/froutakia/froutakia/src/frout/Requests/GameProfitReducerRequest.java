package frout.Requests;

import java.io.Serializable;

public class GameProfitReducerRequest implements Serializable {


    private int jobId;

    private static final long serialVersionUID = 1L;

    public GameProfitReducerRequest(int jobId) {
        this.jobId = jobId;
    }

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public int getJobId() {
        return jobId;
    }
}
