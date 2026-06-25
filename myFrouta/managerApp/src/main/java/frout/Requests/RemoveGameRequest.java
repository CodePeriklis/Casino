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
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }
}
