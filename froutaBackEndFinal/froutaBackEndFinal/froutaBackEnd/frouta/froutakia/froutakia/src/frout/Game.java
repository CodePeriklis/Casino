package frout;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

public class Game implements Serializable {

    private static final long serialVersionUID = 1L;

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
    private boolean availability=true;//ΒΟΗΘΗΤΙΚΗ ΜΕΤΑΒΛΗΤΗ ΩΣΤΕ ΟΤΑΝ ΘΕΛΩ ΝΑ ΚΑΝΩ ΑΦΑΙΡΕΣΗ ΠΑΙΧΝΙΔΙΟΥ
                                      //ΝΑ ΤΟ ΚΑΝΩ ΜΗ ΔΙΑΘΕΣΙΜΟ ΓΙΑ ΝΑ ΜΗΝ ΕΜΦΑΝΙΖΕΤΑΙ ΣΤΟΝ ΠΑΙΚΤΗ

    private Queue<Integer> randomBuffer = new LinkedList<>();
    private final int BUFFER_LIMIT = 50;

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


    

    // όλα τα bets που έγιναν σε αυτό το game
    private List<Bet> bets = new ArrayList<>();
    private Set<String> reviewedPlayerIds = new HashSet<>();
    // Remembers each player's own submitted rating so the review dialog can pre-fill the stars.
    private Map<String, Integer> playerRatings = new HashMap<>();

    public Game(String gameName, String providerName, double stars, int noOfVotes,
                String gameLogo, double minbet, double maxbet, String riskLevel, String hashKey) {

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

    /**
     * Όταν το Game έρχεται μέσω serialization από άλλο component
     * (π.χ. Android manager -> Master -> Worker), κάποια βοηθητικά / derived
     * πεδία μπορεί να έρθουν null ή 0.
     * Εδώ τα ξαναφτιάχνουμε ώστε ο worker να μην πετάει NullPointerException.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();

        if (randomBuffer == null) {
            randomBuffer = new LinkedList<>();
        }

        if (bets == null) {
            bets = new ArrayList<>();
        }

        if (reviewedPlayerIds == null) {
            reviewedPlayerIds = new HashSet<>();
        }

        if (playerRatings == null) {
            playerRatings = new HashMap<>();
        }

        if (betCategory == null) {
            setBetCategoryByMinBet();
        }

        if (multipliers == null || multipliers.length == 0 || jackpot == 0) {
            setRiskProperties();
        }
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

    public String getBetCategory() {
        if (betCategory == null) {
            setBetCategoryByMinBet();
        }
        return betCategory;
    }

    public double[] getMultipliers() {
        if (multipliers == null || multipliers.length == 0) {
            setRiskProperties();
        }
        return multipliers;
    }

    public int getJackpot() {
        if (jackpot == 0) {
            setRiskProperties();
        }
        return jackpot;
    }

    public List<Bet> getBets() {
        if (bets == null) {
            bets = new ArrayList<>();
        }
        return bets;
    }

    public boolean isAvailable() {
        return availability;
    }

    


    public void setAvailability(boolean availability) {
        this.availability = availability;
    }

    public void setGameName(String gameName) {
        this.gameName = gameName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public void setStars(double newAverage) {
        this.stars = newAverage;
    }

    public void setNoOfVotes(int noOfVotes) {
        this.noOfVotes = noOfVotes;
    }

    public void setGameLogo(String gameLogo) {
        this.gameLogo = gameLogo;
    }

    public void setMinbet(double minbet) {
        this.minbet = minbet;
    }

    public void setMaxbet(double maxbet) {
        this.maxbet = maxbet;
    }

    public void setRiskLevel(String riskLevel) {
        this.riskLevel = riskLevel;
    }

    public void setHashKey(String hashKey) {
        this.hashKey = hashKey;
    }

    public void setMultipliers(double[] multipliers) {
        this.multipliers = multipliers;
    }

    public void setBetCategory(String betCategory) {
        this.betCategory = betCategory;
    }

    public void setJackpot(int jackpot) {
        this.jackpot = jackpot;
    }

    public synchronized void addRating(double stars) {
        applyRating(stars);
    }

    public synchronized boolean addRating(String playerId, double stars) {
        String normalizedPlayerId = normalizePlayerId(playerId);
        if (normalizedPlayerId == null) {
            return false;
        }

        if (reviewedPlayerIds.contains(normalizedPlayerId)) {
            // The player is changing an existing review: swap old rating for the new one
            // without adding a new vote, so it counts as one review, not two.
            Integer previous = playerRatings.get(normalizedPlayerId);
            double oldContribution = (previous != null) ? previous : stars;

            if (noOfVotes > 0) {
                double total = this.stars * this.noOfVotes;
                total = total - oldContribution + stars;
                this.stars = total / this.noOfVotes;
            }

            playerRatings.put(normalizedPlayerId, (int) stars);
            return true;
        }

        // First-time review from this player.
        reviewedPlayerIds.add(normalizedPlayerId);
        playerRatings.put(normalizedPlayerId, (int) stars);
        applyRating(stars);
        return true;
    }

    /** Returns the player's own submitted rating (1..5), or 0 if they have not rated this game. */
    public synchronized int getPlayerRating(String playerId) {
        String normalizedPlayerId = normalizePlayerId(playerId);
        if (normalizedPlayerId == null || playerRatings == null) {
            return 0;
        }
        Integer rating = playerRatings.get(normalizedPlayerId);
        return rating == null ? 0 : rating;
    }

    private void applyRating(double stars) {
        double total = this.stars * this.noOfVotes;
        total += stars;
        this.noOfVotes += 1;
        this.stars = total / this.noOfVotes;
    }

    private String normalizePlayerId(String playerId) {
        if (playerId == null) {
            return null;
        }

        String trimmed = playerId.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }



    public Queue<Integer> getRandomBuffer() {
        if (randomBuffer == null) {
            randomBuffer = new LinkedList<>();
        }
        return randomBuffer;
    }

    public int getBufferLimit() {
        return BUFFER_LIMIT > 0 ? BUFFER_LIMIT : 50;
    }
    
}
