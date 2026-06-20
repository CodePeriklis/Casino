package frout.Requests;

import java.io.Serializable;

public class PlayerProfitRequest implements Serializable {
    private String playerId;
    private int jobId=0;

    private static final long serialVersionUID = 1L;
    
    public void setJobId(int jobId) {
        this.jobId = jobId;
    }

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public PlayerProfitRequest(String playerId) {
        this.playerId = playerId;
    }

    public String getPlayerId() {
        return playerId;
    }

    public int getJobId() {
        return jobId;
    }

}