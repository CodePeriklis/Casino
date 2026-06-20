package frout.Requests;

import java.io.Serializable;

public class ShowBalanceRequest implements Serializable{
    private String playerId;

    private static final long serialVersionUID = 1L;

    public ShowBalanceRequest(String playerId){
        this.playerId = playerId;
    }

    public String getPlayerId() {
        return playerId;
    }

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    
}
