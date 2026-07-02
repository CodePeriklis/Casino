package frout.Requests;

import java.io.Serializable;

public class UpdateBalanceRequest implements Serializable{
    private String playerId;
    private Double betAmount;
    private Double payout;

    private static final long serialVersionUID = 1L;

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

    public UpdateBalanceRequest(String playerId, Double betAmount, Double payout){
        this.playerId = playerId;
        this.betAmount = betAmount;
        this.payout = payout;
    }

    public String getPlayerId() {
        return playerId;
    }

    public Double getPayout() {
        return payout;
    }

    public Double getBetAmount() {
        return betAmount;
    }

    public void setBetAmount(Double betAmount) {
        this.betAmount = betAmount;
    }

    public void setPayout(Double payout) {
        this.payout = payout;
    }
    public void setPlayerId(String playerId) {
        this.playerId = playerId;
    }
}
