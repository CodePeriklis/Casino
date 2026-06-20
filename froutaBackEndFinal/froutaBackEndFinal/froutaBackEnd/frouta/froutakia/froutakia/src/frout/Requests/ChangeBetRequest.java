package frout.Requests;

import java.io.Serializable;

public class ChangeBetRequest implements Serializable {

    private double minBet;
    private double maxBet;
    private String gameName;

    private static final long serialVersionUID = 1L;

    public boolean isReplicate = false;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public ChangeBetRequest(String gameName,double minBet,double maxBet) {
        this.minBet=minBet;
        this.maxBet=maxBet;
        this.gameName = gameName;

    }

    public void setMinBet(double minBet) {
        this.minBet = minBet;
    }

    public void setMaxBet(double maxBet) {
        this.maxBet = maxBet;
    }
    public double getMinBet() {
        return minBet;
    }

    public double getMaxBet() {
        return maxBet;
    }

    public String getGameName() {
        return gameName;
    }
}