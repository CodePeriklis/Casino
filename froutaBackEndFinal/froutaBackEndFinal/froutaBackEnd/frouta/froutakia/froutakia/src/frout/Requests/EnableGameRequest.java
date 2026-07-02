package frout.Requests;

import java.io.Serializable;

public class EnableGameRequest implements Serializable {

    private String gameName;

    private static final long serialVersionUID = 1L;

    public EnableGameRequest(String gameName) {
        this.gameName = gameName;
    }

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

    public String getGameName() {
        return gameName;
    }
}
