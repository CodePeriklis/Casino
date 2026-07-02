package frout.Requests;

import java.io.Serializable;

public class UpdateRiskRequest implements Serializable {

    private String gameRisk;
    private String gameName;


    public boolean isReplicate = false;
    private int replicaOwnerIndex = -1;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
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