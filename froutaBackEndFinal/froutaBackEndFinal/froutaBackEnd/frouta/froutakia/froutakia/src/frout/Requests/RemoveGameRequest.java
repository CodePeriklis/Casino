package frout.Requests;

import java.io.Serializable;

public class RemoveGameRequest  implements Serializable{
    private final String gameName;

    private static final long serialVersionUID = 1L;

    public RemoveGameRequest(String gameName) {
        this.gameName = gameName;
    }

    public String getGameName() {
        return gameName;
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
}
