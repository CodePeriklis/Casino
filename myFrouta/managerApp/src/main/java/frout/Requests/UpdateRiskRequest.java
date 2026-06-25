package frout.Requests;

import java.io.Serializable;

public class UpdateRiskRequest implements Serializable {

    private String gameRisk;
    private String gameName;


    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }
    private static final long serialVersionUID = 1L;

    public UpdateRiskRequest(String gameRisk,String gameName) {
        this.gameRisk = gameRisk;
        this.gameName = gameName;
    }

    public String getGameName() {
        return gameName;
    }

    public String getGameRisk() {
        return gameRisk;
    }

}