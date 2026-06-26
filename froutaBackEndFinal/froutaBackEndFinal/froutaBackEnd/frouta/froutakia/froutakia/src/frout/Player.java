package frout;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import frout.Client.Client;
import frout.Requests.AddBalanceRequest;
import frout.Requests.PlayRequest;
import frout.Requests.RateRequest;
import frout.Requests.SearchRequest;
import frout.Config.RuntimeConfig;


public class Player implements Serializable {

    private static final long serialVersionUID = 1L;


    private String playerID;
    private String username;
    private String email;
    private String password;
    private String phoneNumber;

    /*
     * Το balance υπάρχει εδώ μόνο για να μπορεί το Android UI
     * να εμφανίζει την τελευταία γνωστή τιμή.
     *
     * Η πραγματική τιμή του balance ΔΕΝ θεωρούμε ότι βρίσκεται εδώ.
     * Η πραγματική τιμή βρίσκεται στον Worker.
     *
     * Άρα κάθε φορά που κάνουμε addBalance ή play,
     * περιμένουμε απάντηση από τον Master/Worker και ενημερώνουμε αυτό το πεδίο.
     */
    private double balance;

    private String homeAddress;
    private String dateOfBirth;

    // -------------------- ΟΡΙΑ ΣΥΝΑΛΛΑΓΩΝ --------------------

    private int depositLimit;
    private int withdrawalLimit;

    // -------------------- ΣΤΟΙΧΕΙΑ ΣΥΝΔΕΣΗΣ ΜΕ MASTER --------------------

    /*
     * Default τιμές για local testing / emulator.
     *
     * Αν το Android τρέχει σε emulator, συνήθως ΔΕΝ χρησιμοποιούμε localhost,
     * γιατί localhost σημαίνει το ίδιο το κινητό/emulator.
     *
     * Από το Android μπορείς να καλέσεις setMasterConnection(...)
     * και να βάλεις το IP του υπολογιστή που τρέχει τον Master.
     */
    private String masterHost = RuntimeConfig.getMasterEntryHost();
    private int masterPort = RuntimeConfig.getMasterEntryPort();

    /*
     * Εδώ αποθηκεύονται προσωρινά τα αποτελέσματα της τελευταίας αναζήτησης.
     *
     * Το Android μπορεί να κάνει search, να πάρει πίσω λίστα παιχνιδιών,
     * και μετά να επιλέξει ένα παιχνίδι για play ή rate.
     */
    private final List<Game> lastSearchResults = new ArrayList<>();
    private Set<String> favoriteGameNames = new HashSet<>();


    // -------------------- CONSTRUCTORS --------------------

    /*
     * Κανονικός constructor.
     *
     * Αυτός μπορεί να χρησιμοποιηθεί όταν το Android register/login
     * έχει όλα τα στοιχεία του παίκτη.
     */
    public Player(String playerID, String username, String email,
                  String password, String phoneNumber, double balance,
                  String homeAddress, String dateOfBirth) {

        this.playerID = playerID;
        this.username = username;
        this.email = email;
        this.password = password;
        this.phoneNumber = phoneNumber;
        this.balance = balance;
        this.homeAddress = homeAddress;
        this.dateOfBirth = dateOfBirth;
    }

    /*
     * Απλός constructor για login/register.
     *
     * Τον χρησιμοποιούμε όταν το Android ξέρει μόνο playerID και username.
     *
     * Το balance μπαίνει αρχικά 0.0, όχι επειδή αυτό είναι το πραγματικό balance,
     * αλλά επειδή το πραγματικό balance πρέπει να έρθει από τον Worker.
     */
    public Player(String playerID, String username) {
        this(playerID, username, null, null, null, 0.0, null, null);
    }


    // -------------------- GETTERS --------------------

    public String getPlayerID() {
        return playerID;
    }
    public String getUsername() {
        return username;
    }
    public String getEmail() {
        return email;
    }
    public String getPassword() {
        return password;
    }
    public String getPhoneNumber() {
        return phoneNumber;
    }
    public double getBalance() {
        return balance;
    }
    public String getHomeAddress() {
        return homeAddress;
    }
    public String getDateOfBirth() {
        return dateOfBirth;
    }
    public int getDepositLimit() {
        return depositLimit;
    }
    public int getWithdrawalLimit() {
        return withdrawalLimit;
    }
    public String getMasterHost() {
        return masterHost;
    }
    public int getMasterPort() {
        return masterPort;
    }

    public synchronized boolean addFavoriteGame(String gameName) {
        String normalizedGameName = normalizeFavoriteGameName(gameName);
        if (normalizedGameName == null) {
            return false;
        }

        ensureFavoriteGameNames();
        return favoriteGameNames.add(normalizedGameName);
    }

    public synchronized boolean removeFavoriteGame(String gameName) {
        String normalizedGameName = normalizeFavoriteGameName(gameName);
        if (normalizedGameName == null) {
            return false;
        }

        ensureFavoriteGameNames();
        return favoriteGameNames.remove(normalizedGameName);
    }

    public synchronized boolean isFavoriteGame(String gameName) {
        String normalizedGameName = normalizeFavoriteGameName(gameName);
        if (normalizedGameName == null) {
            return false;
        }

        ensureFavoriteGameNames();
        return favoriteGameNames.contains(normalizedGameName);
    }

    public synchronized Set<String> getFavoriteGameNamesSnapshot() {
        ensureFavoriteGameNames();
        return new HashSet<>(favoriteGameNames);
    }

    private void ensureFavoriteGameNames() {
        if (favoriteGameNames == null) {
            favoriteGameNames = new HashSet<>();
        }
    }

    private String normalizeFavoriteGameName(String gameName) {
        if (gameName == null) {
            return null;
        }

        String trimmed = gameName.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // -------------------- SETTERS --------------------

    public void setPlayerID(String playerID) {
        this.playerID = playerID;
    }
    public void setUsername(String username) {
        this.username = username;
    }
    public void setEmail(String email) {
        this.email = email;
    }
    public void setPassword(String password) {
        this.password = password;
    }
    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    /* Αυτό αλλάζει μόνο το τοπικό balance του αντικειμένου Player.
     * Δεν ενημερώνει τον Worker.
     * Για πραγματική ενημέρωση balance πρέπει να γίνει request,
     * π.χ. addBalance(...) ή play(...).
     */
    public void setBalance(double balance) {
        this.balance = balance;
    }

    public void setHomeAddress(String homeAddress) {
        this.homeAddress = homeAddress;
    }

    public void setDateOfBirth(String dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public void setDepositLimit(int depositLimit) {
        this.depositLimit = depositLimit;
    }

    public void setWithdrawalLimit(int withdrawalLimit) {
        this.withdrawalLimit = withdrawalLimit;
    }


    // -------------------- MASTER CONNECTION --------------------

    /*
     * Το Android καλεί αυτή τη μέθοδο για να ορίσει πού βρίσκεται ο Master.
     *
     * Παράδειγμα:
     * player.setMasterConnection("192.168.1.15", 4321);
     */
    public void setMasterConnection(String masterHost, int masterPort) {
        if (masterHost != null && !masterHost.trim().isEmpty()) {
            this.masterHost = masterHost.trim();
        }

        this.masterPort = masterPort;
    }

    /*
     * Κοινή ιδιωτική μέθοδος για όλα τα requests προς τον Master.
     *
     * Δημιουργεί Client, στέλνει το request και επιστρέφει την απάντηση.
     */
    private Object sendRequestToMaster(Object request) {
        Client client = new Client(masterHost, masterPort);
        return client.sendAndReceive(request);
    }


    // -------------------- SEARCH RESULTS --------------------

    /*
     * Επιστρέφει αντίγραφο των τελευταίων αποτελεσμάτων.
     *
     * Δεν επιστρέφουμε απευθείας την πραγματική λίστα,
     * γιατί δεν θέλουμε το Android UI να την αλλάζει κατά λάθος.
     */
    public List<Game> getLastSearchResultsSnapshot() {
        synchronized (lastSearchResults) {
            return new ArrayList<>(lastSearchResults);
        }
    }

    /*
     * Καθαρίζει τα τελευταία αποτελέσματα αναζήτησης.
     *
     * Χρήσιμο όταν ο χρήστης κάνει logout,
     * αλλάζει φίλτρα ή ανοίγει νέα αναζήτηση.
     */
    public void clearLastSearchResults() {
        synchronized (lastSearchResults) {
            lastSearchResults.clear();
        }
    }


    // -------------------- ADD BALANCE --------------------

    /*
     * Προσθέτει tokens στον παίκτη.
     *
     * Το Android καλεί αυτή τη μέθοδο όταν ο χρήστης πατάει Add Balance.
     *
     * Η μέθοδος:
     * 1. ελέγχει αν το ποσό είναι έγκυρο,
     * 2. φτιάχνει AddBalanceRequest,
     * 3. το στέλνει στον Master,
     * 4. περιμένει απάντηση,
     * 5. αν η απάντηση είναι Double, ενημερώνει το τοπικό balance.
     */
    public Object addBalance(double tokens) {
        if (tokens <= 0) {
            return "Tokens must be positive.";
        }

        if (depositLimit > 0 && tokens > depositLimit) {
            return "Deposit amount is higher than the deposit limit.";
        }

        AddBalanceRequest request = new AddBalanceRequest(this.playerID, tokens);

        Object response = sendRequestToMaster(request);
        /*
         * Περιμένουμε ο Worker/Master να επιστρέψει το νέο balance.
         */
        if (response == null) {
            return "No response from Master.";
        }

        if (response instanceof Double) {
            this.balance = (Double) response;
        }

        return response;
    }


    // -------------------- SEARCH --------------------

    /*
     * Κάνει αναζήτηση παιχνιδιών με βάση φίλτρα από το Android UI.
     *
     * Τα φίλτρα μπορούν να είναι null.
     *
     * Αν ένα φίλτρο είναι null, σημαίνει:
     * "μην φιλτράρεις με βάση αυτό".
     */
    public Object search(String providerName, Double minStars, String riskLevel, String betCategory) {
        /*
         * Καθαρίζουμε/διορθώνουμε τα String φίλτρα πριν σταλούν.
         */
        if (providerName != null && providerName.trim().isEmpty()) {
            providerName = null;
        }

        if (riskLevel != null) {
            riskLevel = riskLevel.trim().toLowerCase();

            if (riskLevel.isEmpty()) {
                riskLevel = null;
            } else if (!riskLevel.equals("low") &&
                       !riskLevel.equals("medium") &&
                       !riskLevel.equals("high")) {
                return "Invalid risk level.";
            }
        }

        if (betCategory != null) {
            betCategory = betCategory.trim();

            if (betCategory.isEmpty()) {
                betCategory = null;
            } else if (!betCategory.equals("$") &&
                       !betCategory.equals("$$") &&
                       !betCategory.equals("$$$")) {
                return "Invalid bet category.";
            }
        }

        if (minStars != null && (minStars < 1 || minStars > 5)) {
            return "Stars must be between 1 and 5.";
        }

        SearchRequest request = new SearchRequest(
                this.playerID,
                providerName,
                minStars,
                riskLevel,
                betCategory
        );

        Object response = sendRequestToMaster(request);

        if (response == null) {
            return "No response from Master.";
        }

        /*
         * Ο Master κανονικά πρέπει να επιστρέψει List<Game>.
         */
        if (!(response instanceof List<?>)) {
            return response;
        }

        List<?> results = (List<?>) response;

        /*
         * Αποθηκεύουμε μόνο τα αντικείμενα που είναι όντως Game.
         */
        synchronized (lastSearchResults) {
            lastSearchResults.clear();

            for (Object obj : results) {
                if (obj instanceof Game) {
                    lastSearchResults.add((Game) obj);
                }
            }
        }

        return getLastSearchResultsSnapshot();
    }


    // -------------------- RATE GAME --------------------

    public Object rateGame(int gameIndex, int rating) {
        Game game;

        synchronized (lastSearchResults) {
            if (gameIndex < 0 || gameIndex >= lastSearchResults.size()) {
                return "Invalid game index.";
            }

            game = lastSearchResults.get(gameIndex);
        }

        return rateGame(game.getGameName(), rating);
    }

    public Object rateGame(String gameName, int rating) {
        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        if (rating < 1 || rating > 5) {
            return "Invalid rating. Rating must be between 1 and 5.";
        }

        RateRequest request = new RateRequest(this.playerID, gameName.trim(), rating);

        Object response = sendRequestToMaster(request);

        if (response == null) {
            return "No response from Master.";
        }

        /*
         * Αν ο Master επιστρέψει το νέο average rating,
         * ενημερώνουμε και το αντίστοιχο Game στα τελευταία search results.
         */
        if (response instanceof Double) {
            double newAverage = (Double) response;

            synchronized (lastSearchResults) {
                for (Game g : lastSearchResults) {
                    if (g.getGameName().equals(gameName.trim())) {
                        g.setStars(newAverage);
                        break;
                    }
                }
            }
        }

        return response;
    }


    // -------------------- PLAY GAME --------------------

    public Object play(int gameIndex, double betAmount) {
        Game game;

        synchronized (lastSearchResults) {
            if (gameIndex < 0 || gameIndex >= lastSearchResults.size()) {
                return "Invalid game index.";
            }

            game = lastSearchResults.get(gameIndex);
        }

        return play(game.getGameName(), betAmount);
    }
    public Object play(String gameName, double betAmount) {
        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        if (betAmount <= 0) {
            return "Bet must be positive.";
        }

        PlayRequest request = new PlayRequest(this.playerID, gameName.trim(), betAmount);

        Object response = sendRequestToMaster(request);

        if (response == null) {
            return "No response from Master.";
        }

        if (response instanceof Double) {
            this.balance = (Double) response;
        }

        return response;
    }


    // -------------------- ΒΟΗΘΗΤΙΚΗ ΜΕΘΟΔΟΣ ΓΙΑ UI --------------------

    /*
     * Ελέγχει αν υπάρχουν αποθηκευμένα αποτελέσματα αναζήτησης.
     *
     * Χρήσιμο για το Android:
     * - Αν επιστρέφει false, δεν έχει νόημα να κάνεις play/rate με index.
     */
    public boolean hasSearchResults() {
        synchronized (lastSearchResults) {
            return !lastSearchResults.isEmpty();
        }
    }


    // -------------------- toString --------------------
    /*
     * Χρήσιμο για debugging στο Android Logcat.
     *
     * Δεν εμφανίζουμε password για λόγους ασφάλειας.
     */
    @Override
    public String toString() {
        return "Player{" +
                "playerID='" + playerID + '\'' +
                ", username='" + username + '\'' +
                ", email='" + email + '\'' +
                ", phoneNumber='" + phoneNumber + '\'' +
                ", balance=" + balance +
                ", masterHost='" + masterHost + '\'' +
                ", masterPort=" + masterPort +
                '}';
    }
}
