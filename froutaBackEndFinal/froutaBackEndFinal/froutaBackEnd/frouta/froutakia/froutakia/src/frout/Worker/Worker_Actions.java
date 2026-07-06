package frout.Worker;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.*;

import frout.Bet;
import frout.Game;
import frout.Client.Client;
import frout.Player;
import frout.Sha256;
import frout.PartialResults.GameProfitPartialResult;
import frout.PartialResults.StatsPartialResult;
import frout.PartialResults.SearchPartialResult;
import frout.Requests.*;
import frout.Config.RuntimeConfig;

public class Worker_Actions extends Thread {

    private final Socket connection;
    private WorkerServer workerServer; // Αναφορά στον WorkerServer για πρόσβαση στο HashMap

    public Worker_Actions(Socket connection, WorkerServer workerserver) {
        this.connection = connection;
        this.workerServer = workerserver;
    }

    private void updateStoredGame(Game storedGame, Game incomingGame) {
        storedGame.setProviderName(incomingGame.getProviderName());
        storedGame.setStars(incomingGame.getStars());
        storedGame.setNoOfVotes(incomingGame.getNoOfVotes());
        storedGame.setGameLogo(incomingGame.getGameLogo());
        storedGame.setMinbet(incomingGame.getMinbet());
        storedGame.setMaxbet(incomingGame.getMaxbet());
        storedGame.setRiskLevel(incomingGame.getRiskLevel());
        storedGame.setHashKey(incomingGame.getHashKey());
        storedGame.setBetCategory(incomingGame.getBetCategory());
        storedGame.setMultipliers(incomingGame.getMultipliers());
        storedGame.setJackpot(incomingGame.getJackpot());
        storedGame.setAvailability(incomingGame.isAvailable());
    }

    private boolean hasValidReplicaOwner(int replicaOwnerIndex, String operation) {
        if (replicaOwnerIndex >= 0) {
            return true;
        }

        System.out.println("Worker on port " + workerServer.getPort()
                + " rejected replica " + operation
                + ": replicaOwnerIndex must be >= 0");
        return false;
    }

    private String invalidReplicaOwnerResponse() {
        return "INVALID_REPLICA_OWNER";
    }

    //RECOVERY
    private Object handleRecover(RecoveryRequest request) {
        /*
            GET_REPLICA_OF_OWNER:
            Μας ρωτάει ο Master ως successor του recovering worker.

            Άρα πρέπει να δώσουμε τα replicated data που κρατάμε.
            Αυτά θα μπουν στον recovering worker ως primary data.
        */
        int ownerIndex = request.getOwnerIndex() >= 0
                ? request.getOwnerIndex()
                : request.getWorkerIndex();

        if (request.getMode() == RecoveryRequest.Mode.GET_REPLICA_OF_OWNER) {

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                request.setGames(new HashMap<>(replicatedGames));
            }

            Map<String, Double> replicatedPlayerBalances =
                    workerServer.getReplicatedPlayerBalancesForOwner(ownerIndex);
            synchronized (replicatedPlayerBalances) {
                request.setPlayerBalances(new HashMap<>(replicatedPlayerBalances));
            }

            Map<String, Player> replicatedPlayers =
                    workerServer.getReplicatedPlayersByOwner(ownerIndex);
            synchronized (replicatedPlayers) {
                request.setPlayersById(new HashMap<>(replicatedPlayers));
            }

            Map<String, String> replicatedUsernames =
                    workerServer.getReplicatedUsernameToPlayerIdForOwner(ownerIndex);
            synchronized (replicatedUsernames) {
                request.setUsernameToPlayerId(new HashMap<>(replicatedUsernames));
            }

            request.setRecovered(true);
            return request;
        }

        /*
            GET_PRIMARY_SNAPSHOT:
            The Master asks this worker for its current primary snapshot.

            Άρα πρέπει να δώσουμε τα primary data μας.
            Αυτά θα μπουν στον recovering worker ως replicated data.
        */
        if (request.getMode() == RecoveryRequest.Mode.GET_PRIMARY_SNAPSHOT) {
            synchronized (workerServer.getGames()) {
                request.setGames(new HashMap<>(workerServer.getGames()));
            }

            synchronized (workerServer.getPlayerBalances()) {
                request.setPlayerBalances(new HashMap<>(workerServer.getPlayerBalances()));
            }

            synchronized (workerServer.getPlayersById()) {
                request.setPlayersById(new HashMap<>(workerServer.getPlayersById()));
            }

            synchronized (workerServer.getUsernameToPlayerId()) {
                request.setUsernameToPlayerId(new HashMap<>(workerServer.getUsernameToPlayerId()));
            }

            request.setRecovered(true);
            return request;
        }

        if (request.getMode() == RecoveryRequest.Mode.APPLY_REPLICA_BUCKET) {
            if (!hasValidReplicaOwner(ownerIndex, "recovery sync")) {
                request.setRecovered(false);
                return request;
            }

            workerServer.replaceReplicaBucketForOwner(
                    ownerIndex,
                    request.getGames(),
                    request.getPlayerBalances(),
                    request.getPlayersById(),
                    request.getUsernameToPlayerId()
            );

            // Replica producers keep random buffers warm for failover play paths.
            for (Game game : request.getGames().values()) {
                workerServer.startRandomProducer(game);
            }

            System.out.println("Worker on port " + workerServer.getPort()
                    + " replaced replica bucket for owner " + ownerIndex
                    + " during recovery sync.");

            request.setRecovered(true);
            return request;
        }

        request.setRecovered(false);
        return request;
    }

    // Απενεργοποιεί ένα game ώστε να μην εμφανίζεται πλέον στον παίκτη
    private Object handleRemove(RemoveGameRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "remove game")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game game = replicatedGames.get(request.getGameName());
        
                if (game == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }
        
                game.setAvailability(false);
                System.out.println("Replicated game is now disabled");
                return "GAME_REPLICATE_REMOVED";
            }
        }

        synchronized (workerServer.getGames()) {
            Game game = workerServer.getGames().get(request.getGameName());

            if (game == null) {
                return "GAME_NOT_FOUND";
            }
            if (game.isAvailable() == false){
                return "GAME WAS DISABLED PREVIOUSLY";
            }
    
            game.setAvailability(false);
    
            System.out.println("The game is now disabled");
            System.out.println("Worker on port " + workerServer.getPort()
                    + " removed game: " + request.getGameName());
    
            return "GAME_REMOVED";
        }
    }



    // Ενεργοποιεί ξανά ένα game που είχε αφαιρεθεί
    private Object handleEnablement(EnableGameRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "enable game")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game game = replicatedGames.get(request.getGameName());
        
                if (game == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }
        
                game.setAvailability(true);
                System.out.println("Replicated game is now enabled");
                return "GAME_REPLICATE_ENABLED";
            }
        }

        synchronized (workerServer.getGames()) {

            if (workerServer.getGames().get(request.getGameName())==null) {
                return "GAME_NOT_FOUND";
            }

            (workerServer.getGames().get(request.getGameName())).setAvailability(true);

            if (workerServer.getGames().get(request.getGameName()).isAvailable()) {
                System.out.println("The game is now enabled");
                System.out.println("Worker on port " + workerServer.getPort()
                        + " enabled game: " + request.getGameName());
                return true;
            } else {

                return false;
            }


        }
    }

    // Ενεργοποιεί ξανά ένα game που είχε αφαιρεθεί
    private Object updateRisk(UpdateRiskRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "update risk")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game game = replicatedGames.get(request.getGameName());
        
                if (game == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }
        
                String newRisk = request.getGameRisk();
        
                game.setRiskLevel(newRisk);
        
                if ("low".equalsIgnoreCase(newRisk)) {
                    game.setJackpot(10);
                    game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5});
                } else if ("medium".equalsIgnoreCase(newRisk)) {
                    game.setJackpot(20);
                    game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5});
                } else if ("high".equalsIgnoreCase(newRisk)) {
                    game.setJackpot(40);
                    game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5});
                } else {
                    return "INVALID_RISK_LEVEL";
                }
        
                return "REPLICATE_GAME_RISK_UPDATED";
            }
        }

        synchronized (workerServer.getGames()) {
            Game game = workerServer.getGames().get(request.getGameName());
    
            if (game == null) {
                return "GAME_NOT_FOUND";
            }
    
            String newRisk = request.getGameRisk();
            String oldRisk = game.getRiskLevel();
    
            game.setRiskLevel(newRisk);
    
            if ("low".equalsIgnoreCase(newRisk)) {
                game.setJackpot(10);
                game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5});
            } else if ("medium".equalsIgnoreCase(newRisk)) {
                game.setJackpot(20);
                game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5});
            } else if ("high".equalsIgnoreCase(newRisk)) {
                game.setJackpot(40);
                game.setMultipliers(new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5});
            } else {
                return "INVALID_RISK_LEVEL";
            }
    
            System.out.println("The old riskLevel of the game was: " + oldRisk);
            System.out.println("The new riskLevel of the game is: " + game.getRiskLevel());
    
            return "Risk of game '" + request.getGameName() + "' updated successfully!";
        }
    }


    // Προσθέτει tokens στο balance ενός παίκτη που ανήκει σε αυτόν τον worker
    private Object handleAddBalance(AddBalanceRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "add balance")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Double> replicatedPlayerBalances =
                    workerServer.getReplicatedPlayerBalancesForOwner(ownerIndex);
            synchronized (replicatedPlayerBalances) {
                if (!replicatedPlayerBalances.containsKey(request.getPlayerId())) {
                    return "REPLICATE_PLAYER_BALANCE_NOT_FOUND";
                }

                double oldBalance = replicatedPlayerBalances.get(request.getPlayerId());
                double newBalance = oldBalance + request.getTokens();

                replicatedPlayerBalances.put(request.getPlayerId(), newBalance);

                System.out.println("Worker on port " + workerServer.getPort()
                        + " updated REPLICA balance for player " + request.getPlayerId()
                        + " : " + oldBalance + " -> " + newBalance);

                return newBalance;
            }
        }

        synchronized (workerServer.getPlayerBalances()) {
            if (!workerServer.getPlayerBalances().containsKey(request.getPlayerId())) {
                return "PLAYER_BALANCE_NOT_FOUND";
            }

            double oldBalance = workerServer.getPlayerBalances().get(request.getPlayerId());
            double newBalance = oldBalance + request.getTokens();

            workerServer.getPlayerBalances().put(request.getPlayerId(), newBalance);

            System.out.println("Worker on port " + workerServer.getPort()
                    + " updated balance for player " + request.getPlayerId()
                    + " : " + oldBalance + " -> " + newBalance);

            return newBalance;
        }
    }

    // Εκτελεί ένα bet, υπολογίζει payout και αποθηκεύει το bet στο game
    // Εκτελεί ένα bet, υπολογίζει payout και αποθηκεύει το bet στο σωστό game map
    // Updates one player's favorite game names on either the primary or replica player map.
    private Object handleFavoriteGame(FavoriteGameRequest request) {
        Map<String, Player> targetPlayers;
        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "favorite game")) {
                return invalidReplicaOwnerResponse();
            }
            targetPlayers = workerServer.getReplicatedPlayersByOwner(ownerIndex);
        } else {
            targetPlayers = workerServer.getPlayersById();
        }

        synchronized (targetPlayers) {
            Player player = targetPlayers.get(request.getPlayerId());

            if (player == null) {
                return request.getIsReplicate()
                        ? "REPLICATE_PLAYER_NOT_FOUND"
                        : "PLAYER_NOT_FOUND";
            }

            String gameName = request.getGameName();
            if (gameName == null || gameName.trim().isEmpty()) {
                return "INVALID_GAME_NAME";
            }

            if (request.shouldBeFavorite()) {
                player.addFavoriteGame(gameName);
                return "FAVORITE_ADDED";
            }

            player.removeFavoriteGame(gameName);
            return "FAVORITE_REMOVED";
        }
    }

    private Object handleGetFavorites(GetFavoritesRequest request) {
        Map<String, Player> targetPlayers;
        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "get favorites")) {
                return invalidReplicaOwnerResponse();
            }
            targetPlayers = workerServer.getReplicatedPlayersByOwner(ownerIndex);
        } else {
            targetPlayers = workerServer.getPlayersById();
        }

        synchronized (targetPlayers) {
            Player player = targetPlayers.get(request.getPlayerId());

            if (player == null) {
                return request.getIsReplicate()
                        ? "REPLICATE_PLAYER_NOT_FOUND"
                        : "PLAYER_NOT_FOUND";
            }

            return player.getFavoriteGameNamesSnapshot();
        }
    }

    private Object handlePlay(PlayRequest request) {
        Map<String, Game> targetGames;
        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "play")) {
                return invalidReplicaOwnerResponse();
            }
            targetGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
        } else {
            targetGames = workerServer.getGames();
        }

        synchronized (targetGames) {
            Game game = targetGames.get(request.getGameName());

            if (game == null) {
                return request.getIsReplicate() ? "REPLICATE_GAME_NOT_FOUND" : "GAME_NOT_FOUND";
            }

            double amount = request.getAmount();

            if (amount < game.getMinbet() || amount > game.getMaxbet()) {
                return "BET_OUTSIDE_GAME_LIMITS";
            }

            int randomNumber;

            Queue<Integer> buffer = game.getRandomBuffer();

            synchronized (buffer) {
                while (buffer.isEmpty()) {
                    try {
                        buffer.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return "PLAY_INTERRUPTED";
                    }
                }

                randomNumber = buffer.poll();
                buffer.notifyAll();
            }

            try {
                double payout;
                int selectedIndex;
                double selectedMultiplier;
                boolean jackpot;
                double jackpotMultiplier;

                if (randomNumber % 100 == 0) {
                    selectedIndex = -1;
                    jackpot = true;
                    jackpotMultiplier = game.getJackpot();
                    selectedMultiplier = jackpotMultiplier;
                    payout = amount * jackpotMultiplier;
                    System.out.println("JACKPOT!!!!!");
                } else {
                    selectedIndex = randomNumber % 10;
                    selectedMultiplier = game.getMultipliers()[selectedIndex];
                    jackpot = false;
                    jackpotMultiplier = 0.0;
                    payout = amount * selectedMultiplier;
                    System.out.println("Multiplier selected: " + selectedMultiplier);
                }

                Bet bet = new Bet(
                        request.getPlayerId(),
                        request.getGameName(),
                        request.getAmount(),
                        payout
                );

                game.getBets().add(bet);

                String storageType = request.getIsReplicate() ? "replica" : "primary";

                System.out.println("Worker on port " + workerServer.getPort()
                        + " stored bet on " + storageType
                        + " for player " + request.getPlayerId()
                        + " on game " + request.getGameName()
                        + " Bet amount=" + request.getAmount()
                        + " payout=" + payout);

                return new PlayResponse(
                        true,
                        "PLAY_OK",
                        selectedIndex,
                        selectedMultiplier,
                        jackpot,
                        jackpotMultiplier,
                        payout,
                        0.0
                );

            } catch (Exception e) {
                return "PLAY_ERROR: " + e.getMessage();
            }
        }
    }

    // Φιλτράρει τα games του worker με βάση τα criteria του search request
    private Object handleSearch(SearchRequest request) {
        List<Game> filteredGames = new ArrayList<>();

        if(request.getIsReplicate()){
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "search")) {
                return filteredGames;
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                for (Game game : replicatedGames.values()) {
    
                    if (!game.isAvailable()) {
                        continue;
                    }
    
                    if (request.getProviderName() != null &&
                            !request.getProviderName().equalsIgnoreCase(game.getProviderName())) {
                        continue;
                    }
    
                    if (request.getMinStars() != null &&
                            game.getStars() < request.getMinStars()) {
                        continue;
                    }
    
                    if (request.getRiskLevel() != null &&
                            !request.getRiskLevel().equalsIgnoreCase(game.getRiskLevel())) {
                        continue;
                    }
    
                    if (request.getBetCategory() != null &&
                            !request.getBetCategory().equals(game.getBetCategory())) {
                        continue;
                    }
    
                    filteredGames.add(game);
                }
            }
        }
        else{
            synchronized (workerServer.getGames()) {
                for (Game game : workerServer.getGames().values()) {
    
                    if (!game.isAvailable()) {
                        continue;
                    }
    
                    if (request.getProviderName() != null &&
                            !request.getProviderName().equalsIgnoreCase(game.getProviderName())) {
                        continue;
                    }
    
                    if (request.getMinStars() != null &&
                            game.getStars() < request.getMinStars()) {
                        continue;
                    }
    
                    if (request.getRiskLevel() != null &&
                            !request.getRiskLevel().equalsIgnoreCase(game.getRiskLevel())) {
                        continue;
                    }
    
                    if (request.getBetCategory() != null &&
                            !request.getBetCategory().equals(game.getBetCategory())) {
                        continue;
                    }
    
                    filteredGames.add(game);
                }
            }
        }

        

        return filteredGames;
    }

    // Προσθέτει rating σε game και επιστρέφει το νέο average
    private Object handleRateGame(RateRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "rate game")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game gameToRate = replicatedGames.get(request.getGameName());

                if (gameToRate == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }

                if (!gameToRate.addRating(request.getPlayerId(), request.getRating())) {
                    return "ALREADY_RATED";
                }
                double newAverage = gameToRate.getStars();

                System.out.println("Worker on port " + workerServer.getPort()
                        + " added rating " + request.getRating()
                        + " to REPLICA game " + request.getGameName()
                        + ", new average: " + newAverage
                        + ", votes: " + gameToRate.getNoOfVotes());

                return newAverage;
            }
        }

        synchronized (workerServer.getGames()) {
            Game gameToRate = workerServer.getGames().getOrDefault(request.getGameName(), null);

            if (gameToRate == null) {
                return "GAME_NOT_FOUND";
            }

            if (!gameToRate.addRating(request.getPlayerId(), request.getRating())) {
                return "ALREADY_RATED";
            }
            double newAverage = gameToRate.getStars();

            System.out.println("Worker on port " + workerServer.getPort()
                    + " added rating " + request.getRating()
                    + " for game " + request.getGameName()
                    + ", new average: " + gameToRate.getStars()
                    + ", votes: " + gameToRate.getNoOfVotes());

            return newAverage;
        }
    }

    // Επιστρέφει τη βαθμολογία που έχει δώσει ο συγκεκριμένος παίκτης στο game (0 αν δεν έχει βαθμολογήσει)
    private Object handleGetPlayerRating(GetPlayerRatingRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "get player rating")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game game = replicatedGames.get(request.getGameName());
                if (game == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }
                return game.getPlayerRating(request.getPlayerId());
            }
        }

        synchronized (workerServer.getGames()) {
            Game game = workerServer.getGames().get(request.getGameName());
            if (game == null) {
                return "GAME_NOT_FOUND";
            }
            return game.getPlayerRating(request.getPlayerId());
        }
    }

    // Αλλάζει το minBet ή το maxBet ενός game
    private Object updateBet(ChangeBetRequest request) {

        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "update bet")) {
                return invalidReplicaOwnerResponse();
            }

            Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
            synchronized (replicatedGames) {
                Game game = replicatedGames.get(request.getGameName());
        
                if (game == null) {
                    return "REPLICATE_GAME_NOT_FOUND";
                }
        
                if (request.getMaxBet() == 0) {
                    game.setMinbet(request.getMinBet());
        
                    if (game.getMinbet() >= 5) {
                        game.setBetCategory("$$$");
                    } else if (game.getMinbet() >= 1) {
                        game.setBetCategory("$$");
                    } else {
                        game.setBetCategory("$");
                    }
        
                } else {
                    if (game.getMinbet() > request.getMaxBet()) {
                        return "MaxBet must be >= MinBet ";
                    }
        
                    game.setMaxbet(request.getMaxBet());
                }
        
                return "REPLICATE_GAME_BET_UPDATED";
            }
        }
        
        synchronized (workerServer.getGames()) {
            Game game = workerServer.getGames().get(request.getGameName());

            if (game == null) {
                return "GAME_NOT_FOUND";
            }

            //ΞΕΧΩΡΙΖΟΥΜΕ ΤΙΣ 2 ΠΕΡΙΠΤΩΣΕΙΣ ΑΝΑΛΟΓΑ ΜΕ ΠΟΙΟ ΟΡΙΣΜΑ ΕΙΝΑΙ 0
            if (request.getMaxBet()==0) { //τότε αλλάζουμε το minBet. ΟΜΩΣ ΑΝΑΛΟΓΑ ΜΕ ΤΟ MIBET ΑΛΛΑΖΕΙ ΚΑΙ ΤΟ BETCATEGORY
                game.setMinbet(request.getMinBet());
                if (game.getMinbet()>=5) {
                    game.setBetCategory("$$$");
                } else if (game.getMinbet()>=1) {
                    game.setBetCategory("$$");
                } else {
                    game.setBetCategory("$");
                }
                System.out.println("Worker in port "+workerServer.getPort()+" changed the minbet of "+game.getGameName()+" to "+game.getMinbet());
            } else { //Τότε αλλάζουμε το maxBet
                if (game.getMinbet()>request.getMaxBet()) {
                    return "MaxBet must be >= MinBet ";
                }
                game.setMaxbet(request.getMaxBet());
                System.out.println("Worker in port "+workerServer.getPort()+" changed the maxbet of "+game.getGameName()+" to "+game.getMaxbet());
            }
            return "Bet of game '" + request.getGameName() + "' updated successfully!";

        }
    }

    //LOGIN
    private Object handleLogin(LoginRequest request) {
        if(request.getIsReplicate()){
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "login")) {
                return new AuthResponse(false, invalidReplicaOwnerResponse(), null, request.getUsername());
            }

            Map<String, Player> replicatedPlayers = workerServer.getReplicatedPlayersByOwner(ownerIndex);
            Map<String, String> replicatedUsernames =
                    workerServer.getReplicatedUsernameToPlayerIdForOwner(ownerIndex);
            synchronized (replicatedPlayers) {
                String username = request.getUsername();
    
                if (username == null || username.trim().isEmpty()) {
                    return new AuthResponse(false, "Username cannot be empty", null, null);
                }
    
                if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
                    return new AuthResponse(false, "Password cannot be empty", null, username);
                }
    
                String playerId = replicatedUsernames.get(username);
    
                if (playerId == null) {
                    return new AuthResponse(false, "Account does not exist", null, username);
                }
    
                Player player = replicatedPlayers.get(playerId);
    
                if (player == null) {
                    return new AuthResponse(false, "Account data not found", null, username);
                }
    
                String passwordHash = Sha256.sha256Hex(request.getPassword());
    
                if (!passwordHash.equals(player.getPassword())) {
                    return new AuthResponse(false, "Wrong username or password", null, username);
                }
    
                System.out.println("Sucessor Worker on port " + workerServer.getPort()
                        + " logged in player: " + username
                        + " with id: " + playerId);
    
                return new AuthResponse(true, "Login successful", playerId, username);
            }
        }
        synchronized (workerServer.getPlayersById()) {
            String username = request.getUsername();

            if (username == null || username.trim().isEmpty()) {
                return new AuthResponse(false, "Username cannot be empty", null, null);
            }

            if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
                return new AuthResponse(false, "Password cannot be empty", null, username);
            }

            String playerId = workerServer.getUsernameToPlayerId().get(username);

            if (playerId == null) {
                return new AuthResponse(false, "Account does not exist", null, username);
            }

            Player player = workerServer.getPlayersById().get(playerId);

            if (player == null) {
                return new AuthResponse(false, "Account data not found", null, username);
            }

            String passwordHash = Sha256.sha256Hex(request.getPassword());

            if (!passwordHash.equals(player.getPassword())) {
                return new AuthResponse(false, "Wrong username or password", null, username);
            }

            System.out.println("Worker on port " + workerServer.getPort()
                    + " logged in player: " + username
                    + " with id: " + playerId);

            return new AuthResponse(true, "Login successful", playerId, username);
        }
    }


    //REGISTER

    private Object handleRegister(RegisterRequest request) {
        if(request.getIsReplicate()){
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "register")) {
                return new AuthResponse(false, invalidReplicaOwnerResponse(), null, request.getUsername());
            }

            Map<String, Player> replicatedPlayers = workerServer.getReplicatedPlayersByOwner(ownerIndex);
            Map<String, String> replicatedUsernames =
                    workerServer.getReplicatedUsernameToPlayerIdForOwner(ownerIndex);
            Map<String, Double> replicatedPlayerBalances =
                    workerServer.getReplicatedPlayerBalancesForOwner(ownerIndex);
            synchronized (replicatedPlayers) {
                String username = request.getUsername();
    
                if (username == null || username.trim().isEmpty()) {
                    return new AuthResponse(false, "Username cannot be empty", null, null);
                }
    
                if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
                    return new AuthResponse(false, "Password cannot be empty", null, null);
                }
    
                if (replicatedUsernames.containsKey(username)) {
                    return new AuthResponse(false, "Username already exists", null, username);
                }
    
                String playerId = "p_" + Math.abs(username.hashCode());
                String passwordHash = Sha256.sha256Hex(request.getPassword());
    
                Player player = new Player(
                        playerId,
                        username,
                        request.getEmail(),
                        passwordHash,
                        request.getPhoneNumber(),
                        0.0,
                        request.getHomeAddress(),
                        request.getDateOfBirth()
                );
    
                replicatedPlayers.put(playerId, player);
                replicatedUsernames.put(username, playerId);
                replicatedPlayerBalances.put(playerId, 0.0);
    
                System.out.println("Successor Worker on port " + workerServer.getPort()
                        + " registered player: " + username
                        + " with id: " + playerId);
    
                return new AuthResponse(true, "Register successful", playerId, username);
            }
        }

        synchronized (workerServer.getPlayersById()) {
            String username = request.getUsername();

            if (username == null || username.trim().isEmpty()) {
                return new AuthResponse(false, "Username cannot be empty", null, null);
            }

            if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
                return new AuthResponse(false, "Password cannot be empty", null, null);
            }

            if (workerServer.getUsernameToPlayerId().containsKey(username)) {
                return new AuthResponse(false, "Username already exists", null, username);
            }

            String playerId = "p_" + Math.abs(username.hashCode());
            String passwordHash = Sha256.sha256Hex(request.getPassword());

            Player player = new Player(
                    playerId,
                    username,
                    request.getEmail(),
                    passwordHash,
                    request.getPhoneNumber(),
                    0.0,
                    request.getHomeAddress(),
                    request.getDateOfBirth()
            );

            workerServer.getPlayersById().put(playerId, player);
            workerServer.getUsernameToPlayerId().put(username, playerId);
            workerServer.getPlayerBalances().put(playerId, 0.0);

            System.out.println("Worker on port " + workerServer.getPort()
                    + " registered player: " + username
                    + " with id: " + playerId);

            return new AuthResponse(true, "Register successful", playerId, username);
        }
    }
    



    private boolean isMinesGameName(String gameName) {
        return gameName != null && gameName.toLowerCase(Locale.US).contains("mines");
    }

    private Game findGameByName(Map<String, Game> targetGames, String gameName) {
        Game game = targetGames.get(gameName);
        if (game != null) {
            return game;
        }

        for (Map.Entry<String, Game> entry : targetGames.entrySet()) {
            String storedName = entry.getKey();
            if (storedName != null && gameName != null
                    && (storedName.equalsIgnoreCase(gameName)
                    || (isMinesGameName(storedName) && isMinesGameName(gameName)))) {
                return entry.getValue();
            }
        }

        return null;
    }

    private MinesPlayResponse buildMinesResponse(boolean success, String message, PlayRequest request,
                                                 int[] openedIndexes, double[] openedMultipliers,
                                                 boolean hitMine, double finalMultiplier,
                                                 double payout, double newBalance) {
        return new MinesPlayResponse(
                success,
                message,
                request.getPlayerId(),
                request.getGameName(),
                request.getAmount(),
                request.getBoxesToOpen(),
                openedIndexes,
                openedMultipliers,
                hitMine,
                finalMultiplier,
                payout,
                newBalance
        );
    }

    private int pollSecureRandomNumber(Game game) throws InterruptedException {
        Queue<Integer> buffer = game.getRandomBuffer();

        synchronized (buffer) {
            while (buffer.isEmpty()) {
                buffer.wait();
            }

            int randomNumber = buffer.poll();
            buffer.notifyAll();
            return randomNumber;
        }
    }

    // Executes Mines as a one-shot multiplier game. Balance is still updated by Master,
    // matching the normal PlayRequest path and avoiding double balance/stat updates.
    private Object handleMinesPlay(PlayRequest request) {
        Map<String, Game> targetGames;
        if (request.getIsReplicate()) {
            int ownerIndex = request.getReplicaOwnerIndex();
            if (!hasValidReplicaOwner(ownerIndex, "mines play")) {
                return buildMinesResponse(false, invalidReplicaOwnerResponse(), request,
                        new int[0], new double[0], false, 0.0, 0.0, 0.0);
            }
            targetGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
        } else {
            targetGames = workerServer.getGames();
        }

        synchronized (targetGames) {
            Game game = findGameByName(targetGames, request.getGameName());

            if (game == null) {
                return buildMinesResponse(
                        false,
                        request.getIsReplicate() ? "REPLICATE_GAME_NOT_FOUND" : "GAME_NOT_FOUND",
                        request,
                        new int[0],
                        new double[0],
                        false,
                        0.0,
                        0.0,
                        0.0
                );
            }

            if (!game.isAvailable()) {
                return buildMinesResponse(false, "GAME_DISABLED", request,
                        new int[0], new double[0], false, 0.0, 0.0, 0.0);
            }

            int boxesToOpen = request.getBoxesToOpen();
            double amount = request.getAmount();

            System.out.println("Mines play request received...");
            System.out.println("boxesToOpen = " + boxesToOpen);

            if (boxesToOpen < 1 || boxesToOpen > 10) {
                return buildMinesResponse(false, "INVALID_BOXES_TO_OPEN", request,
                        new int[0], new double[0], false, 0.0, 0.0, 0.0);
            }

            if (amount < game.getMinbet() || amount > game.getMaxbet()) {
                return buildMinesResponse(false, "BET_OUTSIDE_GAME_LIMITS", request,
                        new int[0], new double[0], false, 0.0, 0.0, 0.0);
            }

            double[] multipliers = game.getMultipliers();
            if (multipliers == null || multipliers.length < 10) {
                return buildMinesResponse(false, "MINES_MULTIPLIERS_NOT_AVAILABLE", request,
                        new int[0], new double[0], false, 0.0, 0.0, 0.0);
            }

            List<Integer> availableIndexes = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                availableIndexes.add(i);
            }

            int[] openedIndexes = new int[boxesToOpen];
            double[] openedMultipliers = new double[boxesToOpen];
            boolean hitMine = false;
            double maxMultiplier = 0.0;

            try {
                for (int i = 0; i < boxesToOpen; i++) {
                    int randomNumber = pollSecureRandomNumber(game);
                    int chosenSlot = Math.floorMod(randomNumber, availableIndexes.size());
                    int selectedIndex = availableIndexes.remove(chosenSlot);
                    double selectedMultiplier = multipliers[selectedIndex];

                    openedIndexes[i] = selectedIndex;
                    openedMultipliers[i] = selectedMultiplier;

                    if (selectedMultiplier == 0.0) {
                        hitMine = true;
                    } else if (selectedMultiplier > maxMultiplier) {
                        maxMultiplier = selectedMultiplier;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return buildMinesResponse(false, "INTERRUPTED", request,
                        openedIndexes, openedMultipliers, false, 0.0, 0.0, 0.0);
            }

            double finalMultiplier = hitMine ? 0.0 : maxMultiplier;
            double payout = hitMine ? 0.0 : amount * finalMultiplier;

            Bet bet = new Bet(
                    request.getPlayerId(),
                    request.getGameName(),
                    request.getAmount(),
                    payout
            );

            game.getBets().add(bet);

            String storageType = request.getIsReplicate() ? "replica" : "primary";

            System.out.println("openedIndexes = " + Arrays.toString(openedIndexes));
            System.out.println("openedMultipliers = " + Arrays.toString(openedMultipliers));
            System.out.println("hitMine = " + hitMine);
            System.out.println("payout = " + payout);
            System.out.println("newBalance = pending Master update");
            System.out.println("Worker on port " + workerServer.getPort()
                    + " stored Mines bet on " + storageType
                    + " for player " + request.getPlayerId()
                    + " on game " + request.getGameName()
                    + " Bet amount=" + request.getAmount()
                    + " payout=" + payout);

            return buildMinesResponse(true, "MINES_PLAY_OK", request,
                    openedIndexes, openedMultipliers, hitMine, finalMultiplier, payout, 0.0);
        }
    }

    
    // Διαχειρίζεται όλα τα εισερχόμενα requests προς τον worker
    @Override
    public void run() {
        ObjectInputStream in = null;
        ObjectOutputStream out = null;

        try {
            in = new ObjectInputStream(connection.getInputStream());

            // Διαβάζει το αντικείμενο που στέλνει ο Master
            Object obj = in.readObject();

            // -------- RECOVERY --------
            if(obj instanceof RecoveryRequest){
                RecoveryRequest request = (RecoveryRequest) obj;
                
                Object response = handleRecover(request);
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- ADD GAME --------
            if (obj instanceof Game) {
                Game game = (Game) obj;

                if (game.getIsReplicate()) {
                    out = new ObjectOutputStream(connection.getOutputStream());
                    int ownerIndex = game.getReplicaOwnerIndex();
                    if (!hasValidReplicaOwner(ownerIndex, "add game")) {
                        out.writeObject(invalidReplicaOwnerResponse());
                        out.flush();
                        return;
                    }

                    Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
                    synchronized (replicatedGames) {
                        Game storedGame = replicatedGames.get(game.getGameName());
                        if (storedGame == null) {
                            replicatedGames.put(game.getGameName(), game);
                            workerServer.startRandomProducer(game);
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " stored replicated game: " + game.getGameName());
                            out.writeObject("GAME_REPLICATED");
                        } else if (storedGame.isAvailable()) {
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " ignored replicated add because game already exists: "
                                    + game.getGameName());
                            out.writeObject("GAME_REPLICATE_ALREADY_EXISTS");
                        } else {
                            updateStoredGame(storedGame, game);
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " re-enabled replicated game: " + game.getGameName());
                            out.writeObject("GAME_REPLICATED");
                        }
                
                        out.flush();
                        return;
                    }
                }
            
                synchronized (workerServer.getGames()) {
                    out = new ObjectOutputStream(connection.getOutputStream());

                    Game storedGame = workerServer.getGames().get(game.getGameName());
                    if (storedGame != null) {
                        if (storedGame.isAvailable()) {
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " ignored add because game already exists: "
                                    + game.getGameName());
                            out.writeObject("GAME_ALREADY_EXISTS");
                        } else {
                            updateStoredGame(storedGame, game);
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " re-enabled game: " + game.getGameName());
                            out.writeObject("GAME_UPDATED");
                        }
                    } else {
                        workerServer.getGames().put(game.getGameName(), game);
                        workerServer.startRandomProducer(game);
                        System.out.println("Worker on port " + workerServer.getPort()
                                + " stored game: " + game.getGameName());
                        out.writeObject("GAME_ADDED");
                    }
            
                    out.flush();
                }
                return;
            }

            // -------- REMOVE GAME --------
            if (obj instanceof RemoveGameRequest) {
                RemoveGameRequest request = (RemoveGameRequest) obj;
            
                Object response = handleRemove(request);
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            //------- ENABLE A REMOVED GAME-------
            if (obj instanceof EnableGameRequest) {
                EnableGameRequest enablereq = (EnableGameRequest) obj;
                Object enabled = handleEnablement(enablereq);
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(enabled);
                out.flush();
                return;
            }



            // -------- Update a game's riskLevel --------
            if (obj instanceof UpdateRiskRequest) {
                UpdateRiskRequest request = (UpdateRiskRequest) obj;
            
                Object response = updateRisk(request);
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }


            // -------- ADD BALANCE --------
            if (obj instanceof AddBalanceRequest) {
                AddBalanceRequest request = (AddBalanceRequest) obj;

                
                Object newBalance = handleAddBalance(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(newBalance);
                out.flush();
                return;
            }

            // -------- FAVORITE GAME --------
            if (obj instanceof FavoriteGameRequest) {
                FavoriteGameRequest request = (FavoriteGameRequest) obj;

                Object response = handleFavoriteGame(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- SHOW BALANCE ---------
            if (obj instanceof ShowBalanceRequest) {
                ShowBalanceRequest request = (ShowBalanceRequest) obj;
            
                Object balanceResponse;
            
                if (request.getIsReplicate()) {
                    int ownerIndex = request.getReplicaOwnerIndex();
                    if (!hasValidReplicaOwner(ownerIndex, "show balance")) {
                        balanceResponse = invalidReplicaOwnerResponse();
                    } else {
                        Map<String, Double> replicatedPlayerBalances =
                                workerServer.getReplicatedPlayerBalancesForOwner(ownerIndex);
                        synchronized (replicatedPlayerBalances) {
                            if (!replicatedPlayerBalances.containsKey(request.getPlayerId())) {
                            balanceResponse = "REPLICATE_PLAYER_BALANCE_NOT_FOUND";
                            } else {
                                balanceResponse = replicatedPlayerBalances.get(request.getPlayerId());
                            }
                        }
                    }
                } else {
                    synchronized (workerServer.getPlayerBalances()) {
                        if (!workerServer.getPlayerBalances().containsKey(request.getPlayerId())) {
                            balanceResponse = "PLAYER_BALANCE_NOT_FOUND";
                        } else {
                            balanceResponse = workerServer.getPlayerBalances().get(request.getPlayerId());
                        }
                    }
                }
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(balanceResponse);
                out.flush();
                return;
            }

            // -------- GET FAVORITES ---------
            if (obj instanceof GetFavoritesRequest) {
                GetFavoritesRequest request = (GetFavoritesRequest) obj;

                Object response = handleGetFavorites(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- UPDATE BALANCE ---------
            if (obj instanceof UpdateBalanceRequest) {
                UpdateBalanceRequest request = (UpdateBalanceRequest) obj;
            
                Object balanceResponse;
                double newPlayerBalance;
            
                if (request.getIsReplicate()) {
                    int ownerIndex = request.getReplicaOwnerIndex();
                    if (!hasValidReplicaOwner(ownerIndex, "update balance")) {
                        balanceResponse = invalidReplicaOwnerResponse();
                    } else {
                        Map<String, Double> replicatedPlayerBalances =
                                workerServer.getReplicatedPlayerBalancesForOwner(ownerIndex);
                        synchronized (replicatedPlayerBalances) {
                            if (!replicatedPlayerBalances.containsKey(request.getPlayerId())) {
                            balanceResponse = "REPLICATE_PLAYER_BALANCE_NOT_FOUND";
                            } else {
                                double oldBalance = replicatedPlayerBalances.get(request.getPlayerId());
            
                                newPlayerBalance = oldBalance - request.getBetAmount() + request.getPayout();
            
                                replicatedPlayerBalances.put(request.getPlayerId(), newPlayerBalance);
            
                                balanceResponse = newPlayerBalance;
                            }
                        }
                    }
                } else {
                    synchronized (workerServer.getPlayerBalances()) {
                        if (!workerServer.getPlayerBalances().containsKey(request.getPlayerId())) {
                            balanceResponse = "PLAYER_BALANCE_NOT_FOUND";
                        } else {
                            double oldBalance = workerServer.getPlayerBalances().get(request.getPlayerId());
            
                            newPlayerBalance = oldBalance - request.getBetAmount() + request.getPayout();
            
                            workerServer.getPlayerBalances().put(request.getPlayerId(), newPlayerBalance);
            
                            balanceResponse = newPlayerBalance;
                        }
                    }
                }
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(balanceResponse);
                out.flush();
                return;
            }

            // -------- SEARCH --------
            if (obj instanceof SearchRequest) {
                SearchRequest request = (SearchRequest) obj;
                String jobId = request.getJobId();

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(true);
                out.flush();
                
                @SuppressWarnings("unchecked") //Generated by IDE, χωρίς αυτό μου κάνει παρατήρηση ότι το response
                                               // είναι unchecked cast από Object σε List<Game>
                List<Game> response = (List<Game>) handleSearch(request);
                

                sendPartialToReducer(new SearchPartialResult(jobId, response));

                return;
            }


            // -------- REPLICATE BET REQUEST --------
            if (obj instanceof ReplicateBetRequest) {
                ReplicateBetRequest request = (ReplicateBetRequest) obj;
            
                Object response;

                int ownerIndex = request.getReplicaOwnerIndex();
                if (!hasValidReplicaOwner(ownerIndex, "replicate bet")) {
                    response = invalidReplicaOwnerResponse();
                } else {
                    Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
                    synchronized (replicatedGames) {
                        Game game = replicatedGames.get(request.getGameName());
            
                        if (game == null) {
                            response = "REPLICATE_GAME_NOT_FOUND";
                        } else {
                            Bet bet = new Bet(
                                    request.getPlayerId(),
                                    request.getGameName(),
                                    request.getAmount(),
                                    request.getPayout()
                            );
            
                            game.getBets().add(bet);
            
                            System.out.println("Worker on port " + workerServer.getPort()
                                    + " replicated bet for player " + request.getPlayerId()
                                    + " on game " + request.getGameName()
                                    + " amount=" + request.getAmount()
                                    + " payout=" + request.getPayout());
            
                            response = "BET_REPLICATED";
                        }
                    }
                }
            
                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- PLAY --------
            if (obj instanceof PlayRequest) {
                PlayRequest request = (PlayRequest) obj;

                Object response = isMinesGameName(request.getGameName())
                        ? handleMinesPlay(request)
                        : handlePlay(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- RATE GAME --------
            if (obj instanceof RateRequest) {
                RateRequest request = (RateRequest) obj;

                Object response = handleRateGame(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- GET PLAYER'S OWN RATING (for pre-filling the review dialog) --------
            if (obj instanceof GetPlayerRatingRequest) {
                GetPlayerRatingRequest request = (GetPlayerRatingRequest) obj;

                Object response = handleGetPlayerRating(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // ---------SHOW_PROFIT_PER_PLAYER------------------");

            if (obj instanceof PlayerProfitRequest) {
                PlayerProfitRequest req = (PlayerProfitRequest)  obj;
                String playerId = req.getPlayerId();
                String jobId = req.getJobId();

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(true);
                out.flush();

                double totalProfit=0;

                if(req.getIsReplicate()){
                    int ownerIndex = req.getReplicaOwnerIndex();
                    if (!hasValidReplicaOwner(ownerIndex, "player profit")) {
                        sendPartialToReducer(new StatsPartialResult(jobId, totalProfit));
                        return;
                    }

                    Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
                    synchronized (replicatedGames) {
                        for (Game g: replicatedGames.values()) {
                            for (Bet b : g.getBets()) {
                                if (b.getPlayerId().equals(playerId)) {
                                    totalProfit += b.getPayout()- b.getAmount();
                                }
                            }
                        }
                    }
                }
                else{
                    synchronized (workerServer.getGames()) {

                        for (Game g: workerServer.getGames().values()) {
                            for (Bet b : g.getBets()) {
                                if (b.getPlayerId().equals(playerId)) {
                                    totalProfit += b.getPayout()- b.getAmount();
                                }
                            }
                        }
                    }
                }

                
                sendPartialToReducer(new StatsPartialResult(jobId, totalProfit));
                return;
            }

            //// ---------SHOW_PROFIT_PER_GAME------------------");

            if (obj instanceof GameProfitRequest) {
                GameProfitRequest req = (GameProfitRequest) obj;
                String providerName = req.getProviderName();
                String jobId = req.getJobId();

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(true);
                out.flush();

                Map<String, Double> localGameProfits = new HashMap<>();

                if(req.getIsReplicate()){
                    int ownerIndex = req.getReplicaOwnerIndex();
                    if (!hasValidReplicaOwner(ownerIndex, "game profit")) {
                        sendPartialToReducer(new GameProfitPartialResult(jobId, localGameProfits));
                        return;
                    }

                    Map<String, Game> replicatedGames = workerServer.getReplicatedGamesForOwner(ownerIndex);
                    synchronized (replicatedGames) {
                        for (Game g : replicatedGames.values()) {
    
                            if (providerName != null &&
                                    !providerName.equalsIgnoreCase(g.getProviderName())) {
                                continue;
                            }
    
                            double gameProfit = 0.0;
    
                            for (Bet b : g.getBets()) {
                                gameProfit += (b.getAmount() - b.getPayout());
                            }
    
                            localGameProfits.put(g.getGameName(), gameProfit);
                        }
                    }
                }
                else{
                    synchronized (workerServer.getGames()) {
                        for (Game g : workerServer.getGames().values()) {
    
                            if (providerName != null &&
                                    !providerName.equalsIgnoreCase(g.getProviderName())) {
                                continue;
                            }
    
                            double gameProfit = 0.0;
    
                            for (Bet b : g.getBets()) {
                                gameProfit += (b.getAmount() - b.getPayout());
                            }
    
                            localGameProfits.put(g.getGameName(), gameProfit);
                        }
                    }
                }

                

                sendPartialToReducer(new GameProfitPartialResult(jobId, localGameProfits));
                return;
            }

            // -------- REGISTER PLAYER --------
            if (obj instanceof RegisterRequest) {
                RegisterRequest request = (RegisterRequest) obj;

                Object response = handleRegister(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }

            // -------- LOGIN PLAYER --------
            if (obj instanceof LoginRequest) {
                LoginRequest request = (LoginRequest) obj;

                Object response = handleLogin(request);

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(response);
                out.flush();
                return;
            }






            // ---------CHANGE THE BET(MIN OR MAX) OF A GAME------------------");
            if (obj instanceof ChangeBetRequest) {
                ChangeBetRequest req = (ChangeBetRequest) obj;



                out = new ObjectOutputStream(connection.getOutputStream());
                Object response = updateBet(req);
                out.writeObject(response);
                out.flush();
                return;



            }

            // ---------MANAGER: STATUS PER GAME (ACTIVE / INACTIVE / NOT_ADDED)------------------
            if (obj instanceof ManagerListGameStatusesRequest) {
                ManagerListGameStatusesRequest req = (ManagerListGameStatusesRequest) obj;

                Map<String, String> statuses = new HashMap<>();
                synchronized (workerServer.getGames()) {
                    Map<String, Game> games = workerServer.getGames();
                    for (String gameName : req.getGameNames()) {
                        Game game = games.get(gameName);
                        if (game == null) {
                            statuses.put(gameName, "NOT_ADDED");
                        } else if (game.isAvailable()) {
                            statuses.put(gameName, "ACTIVE");
                        } else {
                            statuses.put(gameName, "INACTIVE");
                        }
                    }
                }

                out = new ObjectOutputStream(connection.getOutputStream());
                out.writeObject(statuses);
                out.flush();
                return;
            }

            System.out.println("Unsupported object type received by worker.");

        } catch (IOException | ClassNotFoundException e) {
            e.printStackTrace();
        } finally {
            try {
                if (in != null) in.close();
            } catch (IOException e) {
                e.printStackTrace();
            }

            try {
                if (out != null) out.close();
            } catch (IOException e) {
                e.printStackTrace();
            }

            try {
                if (connection != null) connection.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }




    // Στέλνει partial result στον reducer
    private void sendPartialToReducer(Object partialObject) {
        new Client(
                RuntimeConfig.getReducerHost(),
                RuntimeConfig.getReducerPort()
        ).sendObject(partialObject);
    }
}
