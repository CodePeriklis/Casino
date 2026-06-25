package frout.Requests;

import java.io.Serializable;

public class EnableGameRequest implements Serializable {

    private String gameName;

    private static final long serialVersionUID = 1L;

    public EnableGameRequest(String gameName) {
        this.gameName = gameName;
    }

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public String getGameName() {
        return gameName;
    }
}
