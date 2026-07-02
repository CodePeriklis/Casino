package frout;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Game implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean isReplicate = false;
    private int replicaOwnerIndex = -1;

    public boolean getIsReplicate() {
        return isReplicate;
    }

    public void setIsReplicate(boolean isReplicate) {
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
    }

    private String gameName;
    private String providerName;
    private double stars;
    private int noOfVotes;
    private String gameLogo;
    private double minbet;
    private double maxbet;
    private String riskLevel;
    private String hashKey;
    private double[] multipliers;
    private String betCategory;
    private int jackpot;
    private boolean availability = true;

    private List<Bet> bets = new ArrayList<>();

    public Game(String gameName,
                String providerName,
                double stars,
                int noOfVotes,
                String gameLogo,
                double minbet,
                double maxbet,
                String riskLevel,
                String hashKey) {

        this.gameName = gameName;
        this.providerName = providerName;
        this.stars = stars;
        this.noOfVotes = noOfVotes;
        this.gameLogo = gameLogo;
        this.minbet = minbet;
        this.maxbet = maxbet;
        this.riskLevel = riskLevel;
        this.hashKey = hashKey;

        setBetCategoryByMinBet();
        setRiskProperties();
    }

    private void setBetCategoryByMinBet() {
        if (minbet >= 5) {
            betCategory = "$$$";
        } else if (minbet >= 1) {
            betCategory = "$$";
        } else {
            betCategory = "$";
        }
    }

    private void setRiskProperties() {
        if ("low".equalsIgnoreCase(riskLevel)) {
            multipliers = new double[]{0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5};
            jackpot = 10;
        } else if ("medium".equalsIgnoreCase(riskLevel)) {
            multipliers = new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5};
            jackpot = 20;
        } else {
            multipliers = new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5};
            jackpot = 40;
        }
    }

    public synchronized void addRating(double stars) {
        double total = this.stars * this.noOfVotes;
        total += stars;
        this.noOfVotes += 1;
        this.stars = total / this.noOfVotes;
    }

    public String getGameName() {
        return gameName;
    }

    public String getProviderName() {
        return providerName;
    }

    public double getStars() {
        return stars;
    }

    public int getNoOfVotes() {
        return noOfVotes;
    }

    public String getGameLogo() {
        return gameLogo;
    }

    public double getMinbet() {
        return minbet;
    }

    public double getMaxbet() {
        return maxbet;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getHashKey() {
        return hashKey;
    }

    public double[] getMultipliers() {
        return multipliers;
    }

    public String getBetCategory() {
        return betCategory;
    }

    public int getJackpot() {
        return jackpot;
    }

    public boolean isAvailable() {
        return availability;
    }

    public List<Bet> getBets() {
        return bets;
    }

    public void setStars(double stars) {
        this.stars = stars;
    }

    public void setNoOfVotes(int noOfVotes) {
        this.noOfVotes = noOfVotes;
    }

    public void setAvailability(boolean availability) {
        this.availability = availability;
    }

    @Override
    public String toString() {
        return gameName + " - " + providerName;
    }
}