package frout.Master;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.IOException;
import java.io.EOFException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import frout.Game;
import frout.Client.Client;
import frout.GameProfitResult;
import frout.Requests.*;
import frout.Config.RuntimeConfig;

public class Master_Actions extends Thread {

    private final Socket connection;
    private final String masterId;

    ObjectInputStream in;
    ObjectOutputStream out;

    public Master_Actions(Socket connection, String masterId) {
        this.connection = connection;
        this.masterId = masterId;
    }

    private void log(String message) {
        System.out.println("[Master " + masterId + "] " + message);
    }

    public void run() {
        try {
            connection.setSoTimeout(RuntimeConfig.getInboundRequestTimeoutMs());
            in = new ObjectInputStream(connection.getInputStream());
            Object req = in.readObject();
    
            log("received request from "
                + connection.getInetAddress()
                + " type=" + (req == null ? "null" : req.getClass().getSimpleName()));

            connection.setSoTimeout(RuntimeConfig.getSocketReadTimeoutMs());
            out = new ObjectOutputStream(connection.getOutputStream());


            // -------------------- CASE 0: RECOVER WORKER DATA --------------------
            if (req instanceof RecoveryRequest) {
                RecoveryRequest request = (RecoveryRequest) req;

                System.out.println("Master received recovery request from worker: "
                        + request.getWorkerIndex());

                /*
                    Βήμα 1:
                    Ρωτάμε τον successor του worker που επανήλθε.

                    Ο successor κρατάει ως replica τα primary δεδομένα του recovering worker.
                    Αυτά πρέπει να γίνουν ξανά primary στον recovered worker.
                */
                request.setRecovered(false);
                request.setHalfRecovered(false);

                Object successorResponse = forwardRecoverToWorker(request);

                if (!(successorResponse instanceof RecoveryRequest)) {
                    System.out.println("Something went wrong while recovering primary data");
                    out.writeObject("RECOVERY_FAILED");
                    out.flush();
                    return;
                }

                RecoveryRequest recoveredData = (RecoveryRequest) successorResponse;

                if (!recoveredData.getRecovered()) {
                    System.out.println("Successor did not return valid primary recovery data");
                    out.writeObject("RECOVERY_FAILED");
                    out.flush();
                    return;
                }

                /*
                    Βήμα 2:
                    Ρωτάμε τον predecessor του worker που επανήλθε.

                    Ο recovering worker πρέπει να κρατάει replica των primary δεδομένων
                    του predecessor του.
                */
                recoveredData.setRecovered(false);
                recoveredData.setHalfRecovered(true);

                Object predecessorResponse = forwardRecoverToPredecessorWorker(recoveredData);

                if (!(predecessorResponse instanceof RecoveryRequest)) {
                    System.out.println("Something went wrong while recovering replicated data");
                    out.writeObject("RECOVERY_FAILED");
                    out.flush();
                    return;
                }

                RecoveryRequest finalRecoveredData = (RecoveryRequest) predecessorResponse;

                if (!finalRecoveredData.getRecovered()) {
                    System.out.println("Predecessor did not return valid replicated recovery data");
                    out.writeObject("RECOVERY_FAILED");
                    out.flush();
                    return;
                }

                System.out.println("Sending recovery data to worker "
                        + finalRecoveredData.getWorkerIndex());

                out.writeObject(finalRecoveredData);
                out.flush();
                return;
            }
            

            // -------------------- CASE 1: REGISTER PLAYER --------------------
            if (req instanceof RegisterRequest) {
                RegisterRequest registerReq = (RegisterRequest) req;

                System.out.println("Master received register request for username: "
                        + registerReq.getUsername());

                Object workerResponse = forwardRegisterToWorker(registerReq);

                if (workerResponse instanceof AuthResponse
                        && ((AuthResponse) workerResponse).isSuccess()) {

                    registerReq.setIsReplicate(true);
                    Object replicaResponse = forwardRegisterToWorker(registerReq);

                    if (replicaResponse instanceof AuthResponse
                            && ((AuthResponse) replicaResponse).isSuccess()) {

                        System.out.println("Player " + registerReq.getUsername()
                                + " replicated successfully!");

                    } else {
                        System.out.println("WARNING: Player " + registerReq.getUsername()
                                + " registered on primary, but replication failed. Response: "
                                + replicaResponse);
                    }

                    registerReq.setIsReplicate(false);

                    out.writeObject(workerResponse);

                } else if (workerResponse instanceof AuthResponse) {
                    out.writeObject(workerResponse);

                } else {
                    registerReq.setIsReplicate(true);
                    Object workerResponse2 = forwardRegisterToWorker(registerReq);

                    if (workerResponse2 instanceof AuthResponse) {
                        out.writeObject(workerResponse2);
                    } else {
                        out.writeObject(new AuthResponse(false,
                                "Failed to contact worker for register",
                                null,
                                registerReq.getUsername()));
                    }

                    registerReq.setIsReplicate(false);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 2: LOGIN PLAYER --------------------
            if (req instanceof LoginRequest) {
                LoginRequest loginReq = (LoginRequest) req;

                System.out.println("Master received login request for username: "
                        + loginReq.getUsername());

                Object workerResponse = forwardLoginToWorker(loginReq);

                if (workerResponse != null) {
                    out.writeObject(workerResponse);

                } else {
                    loginReq.setIsReplicate(true);
                    Object workerResponse2 = forwardLoginToWorker(loginReq);
                    if(workerResponse2 != null){
                        out.writeObject(workerResponse2);
                    }
                    else{
                        out.writeObject(new AuthResponse(false,
                            "Failed to contact worker for login",
                            null,
                            loginReq.getUsername()));
                    }
                }

                out.flush();
                return;
            }

            /// -------------------- CASE 3: ADD GAME --------------------
            if (req instanceof Game) {
                Game g = (Game) req;

                System.out.println("Received game from client: " + g.getGameName());

                g.setAvailability(true);
                g.setIsReplicate(false);
                Object workerResponse = forwardGameToWorker(g);

                if ("GAME_ADDED".equals(workerResponse) || "GAME_UPDATED".equals(workerResponse)) {
                    g.setIsReplicate(true);
                    Object replicaResponse = forwardGameToWorker(g);
                    g.setIsReplicate(false);

                    if ("GAME_REPLICATED".equals(replicaResponse)) {
                        System.out.println("Game " + g.getGameName() + " replicated successfully!");
                        if ("GAME_UPDATED".equals(workerResponse)) {
                            out.writeObject("Game " + g.getGameName() + " updated successfully!");
                        } else {
                            out.writeObject("Game " + g.getGameName() + " added successfully!");
                        }
                    } else {
                        System.out.println("WARNING: Game " + g.getGameName()
                                + " was added on primary, but replication failed. Response: "
                                + replicaResponse);
                        out.writeObject("GAME_ADDED_ON_PRIMARY_BUT_REPLICATION_FAILED: " + replicaResponse);
                    }

                } else if ("GAME_ALREADY_EXISTS".equals(workerResponse)) {
                    out.writeObject("GAME_ALREADY_EXISTS");

                } else {
                    System.out.println("Primary worker unavailable while adding game "
                            + g.getGameName() + ". Trying successor replica...");

                    g.setIsReplicate(true);
                    Object replicaResponse = forwardGameToWorker(g);
                    g.setIsReplicate(false);

                    if ("GAME_REPLICATED".equals(replicaResponse)) {
                        out.writeObject("GAME_ADDED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else {
                        out.writeObject("FAILED_TO_ADD_GAME: primaryResponse="
                                + workerResponse + ", replicaResponse=" + replicaResponse);
                    }
                }

                out.flush();
                return;
            }

            // -------------------- CASE 4: REMOVE GAME --------------------
            if (req instanceof RemoveGameRequest) {
                RemoveGameRequest removeReq = (RemoveGameRequest) req;
                System.out.println("Master received remove request for: " + removeReq.getGameName());

                removeReq.setIsReplicate(false);
                Object workerResponse = forwardRemoveGameToWorker(removeReq);

                if ("GAME_REMOVED".equals(workerResponse)) {
                    removeReq.setIsReplicate(true);
                    Object replicaResponse = forwardRemoveGameToWorker(removeReq);
                    removeReq.setIsReplicate(false);

                    if ("GAME_REPLICATE_REMOVED".equals(replicaResponse)) {
                        System.out.println("Game " + removeReq.getGameName()
                                + " replicate removed successfully!");
                        out.writeObject("Game " + removeReq.getGameName() + " removed successfully!");
                    } else {
                        System.out.println("WARNING: Game " + removeReq.getGameName()
                                + " was removed on primary, but replication failed. Response: "
                                + replicaResponse);
                        out.writeObject("GAME_REMOVED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary worker unavailable while removing "
                            + removeReq.getGameName() + ". Trying successor replica...");

                    removeReq.setIsReplicate(true);
                    Object replicaResponse = forwardRemoveGameToWorker(removeReq);
                    removeReq.setIsReplicate(false);

                    if ("GAME_REPLICATE_REMOVED".equals(replicaResponse)) {
                        out.writeObject("GAME_REMOVED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else {
                        out.writeObject("FAILED_TO_REMOVE_GAME: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");
                } else if ("GAME WAS DISABLED PREVIOUSLY".equals(workerResponse)) {
                    out.writeObject("GAME WAS DISABLED PREVIOUSLY");
                } else {
                    out.writeObject("FAILED_TO_REMOVE_GAME: " + workerResponse);
                }

                out.flush();
                return;
            }
            // -------------------- CASE 5: SEARCH --------------------
            if (req instanceof SearchRequest) {


                SearchRequest filter = (SearchRequest) req;

                System.out.println("Received search request:");
                System.out.println("Provider = " + filter.getProviderName());
                System.out.println("MinStars = " + filter.getMinStars());
                System.out.println("RiskLevel = " + filter.getRiskLevel());
                System.out.println("BetCategory = " + filter.getBetCategory());

                Object response = forwardSearchToAllWorkers(filter);
                if(!(response instanceof List<?>)){
                    out.writeObject("Failed to contact worker");
                }
                else{
                    out.writeObject(response);
                }
                out.flush();
                return;
            }

            //--------CASE 6: ENABLE A REMOVED GAME----------
            if (req instanceof EnableGameRequest) {
                EnableGameRequest enableReq = (EnableGameRequest) req;

                System.out.println("Master received enable request for: " + enableReq.getGameName());

                enableReq.setIsReplicate(false);
                Object workerResponse = forwardEnableToWorker(enableReq);

                if (Boolean.TRUE.equals(workerResponse)) {
                    enableReq.setIsReplicate(true);
                    Object replicaResponse = forwardEnableToWorker(enableReq);
                    enableReq.setIsReplicate(false);

                    if ("GAME_REPLICATE_ENABLED".equals(replicaResponse)) {
                        System.out.println("Game " + enableReq.getGameName()
                                + " replicate enabled successfully!");
                        out.writeObject("Game " + enableReq.getGameName() + " enabled succesfuly!");
                    } else {
                        System.out.println("WARNING: Game " + enableReq.getGameName()
                                + " was enabled on primary, but replication failed. Response: "
                                + replicaResponse);
                        out.writeObject("GAME_ENABLED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary worker unavailable while enabling "
                            + enableReq.getGameName() + ". Trying successor replica...");

                    enableReq.setIsReplicate(true);
                    Object replicaResponse = forwardEnableToWorker(enableReq);
                    enableReq.setIsReplicate(false);

                    if ("GAME_REPLICATE_ENABLED".equals(replicaResponse)) {
                        out.writeObject("GAME_ENABLED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else {
                        out.writeObject("FAILED_TO_ENABLE_GAME: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");

                } else {
                    out.writeObject("FAILED_TO_ENABLE_GAME: " + workerResponse);
                }

                out.flush();
                return;
            }



            // -------------------- CASE 7: PLAY REQUEST --------------------
            if (req instanceof PlayRequest) {
                PlayRequest playReq = (PlayRequest) req;

                System.out.println("Master received play request:");
                System.out.println("Player = " + playReq.getPlayerId());
                System.out.println("Game = " + playReq.getGameName());
                System.out.println("Amount = " + playReq.getAmount());

                if (isMinesGameName(playReq.getGameName())) {
                    System.out.println("boxesToOpen = " + playReq.getBoxesToOpen());
                    handleMinesPlayRequest(playReq);
                    return;
                }

                // 1. Πάρε balance από τον primary player worker.
                // Αν ο primary worker έχει πέσει ή δεν έχει το balance, δοκίμασε το replica.
                ShowBalanceRequest balanceReq = new ShowBalanceRequest(playReq.getPlayerId());

                Object balanceObj = forwardShowBalanceToWorker(balanceReq);

                boolean balanceReadFromReplica = false;

                if (balanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(balanceObj)) {
                    System.out.println("Primary player worker did not return balance. Trying successor replica...");

                    balanceReq.setIsReplicate(true);
                    balanceObj = forwardShowBalanceToWorker(balanceReq);
                    balanceReq.setIsReplicate(false);

                    balanceReadFromReplica = true;
                }

                if (!(balanceObj instanceof Double)) {
                    out.writeObject("FAILED_TO_GET_BALANCE");
                    out.flush();
                    return;
                }

                double balance = (Double) balanceObj;

                if (balance < playReq.getAmount()) {
                    out.writeObject("Insufficient funds!");
                    out.flush();
                    return;
                }

                // 2. Εκτέλεσε το παιχνίδι στον primary game worker.
                // Αν ο primary game worker έχει πέσει, δοκίμασε τον successor με isReplicate=true.
                playReq.setIsReplicate(false);

                Object playResponse = sendToRoutedWorker(
                        playReq.getGameName(),
                        playReq,
                        "Master forwarding play request for game '" + playReq.getGameName() + "' to worker "
                );

                boolean playExecutedOnReplica = false;

                if (playResponse == null || "GAME_NOT_FOUND".equals(playResponse)) {
                    System.out.println("Primary game worker did not execute play. Trying successor replica...");

                    playReq.setIsReplicate(true);

                    playResponse = sendToSuccessorWorker(
                            playReq.getGameName(),
                            playReq,
                            "Master forwarding play request for game '" + playReq.getGameName() + "' to successor worker "
                    );

                    playReq.setIsReplicate(false);

                    playExecutedOnReplica = true;
                }

                PlayResponse playResult;

                if (playResponse instanceof PlayResponse) {
                    playResult = (PlayResponse) playResponse;

                    if (!playResult.isSuccess()) {
                        out.writeObject(playResult);
                        out.flush();
                        return;
                    }
                } else if (playResponse instanceof Double) {
                    double legacyPayout = (Double) playResponse;
                    playResult = new PlayResponse(
                            true,
                            "PLAY_OK",
                            -1,
                            0.0,
                            false,
                            0.0,
                            legacyPayout,
                            0.0
                    );
                } else {
                    out.writeObject("PLAY_FAILED: " + playResponse);
                    out.flush();
                    return;
                }

                double payout = playResult.getPayout();

                // 3. Κάνε replicate το bet ΜΟΝΟ αν το play έγινε στον primary.
                // Αν το play έγινε ήδη στο replica, δεν το ξαναστέλνουμε στο ίδιο replica.
                if (!playExecutedOnReplica) {
                    ReplicateBetRequest replicateBetReq = new ReplicateBetRequest(
                            playReq.getPlayerId(),
                            playReq.getGameName(),
                            playReq.getAmount(),
                            payout
                    );

                    Object replicateBetResponse = forwardReplicateBetToWorker(replicateBetReq);

                    if ("BET_REPLICATED".equals(replicateBetResponse)) {
                        System.out.println("Bet replicated successfully for game "
                                + playReq.getGameName());
                    } else {
                        System.out.println("WARNING: Bet was stored on primary, but replication failed for game "
                                + playReq.getGameName()
                                + ". Response: " + replicateBetResponse);
                    }
                } else {
                    System.out.println("Bet executed on replica for game "
                            + playReq.getGameName()
                            + " because the primary game worker was unavailable.");
                }

                // 4. Ενημέρωσε balance στον primary player worker.
                // Αν ο primary player worker έχει πέσει ή δεν έχει το balance, ενημέρωσε το replica.
                UpdateBalanceRequest updateReq = new UpdateBalanceRequest(
                        playReq.getPlayerId(),
                        playReq.getAmount(),
                        payout
                );

                Object newBalanceObj;

                if (balanceReadFromReplica) {
                    updateReq.setIsReplicate(true);
                    newBalanceObj = forwardUpdateBalanceToWorker(updateReq);
                    updateReq.setIsReplicate(false);
                } else {
                    updateReq.setIsReplicate(false);
                    newBalanceObj = forwardUpdateBalanceToWorker(updateReq);

                    if (newBalanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(newBalanceObj)) {
                        System.out.println("Primary player worker did not update balance. Trying successor replica...");

                        updateReq.setIsReplicate(true);
                        newBalanceObj = forwardUpdateBalanceToWorker(updateReq);
                        updateReq.setIsReplicate(false);

                        balanceReadFromReplica = true;
                    }
                }

                if (!(newBalanceObj instanceof Double)) {
                    out.writeObject("FAILED_TO_UPDATE_BALANCE");
                    out.flush();
                    return;
                }

                double newBalance = (Double) newBalanceObj;

                // 5. Κάνε replicate το νέο balance μόνο αν ενημερώθηκε ο primary.
                // Αν ενημερώθηκε ήδη το replica επειδή είχε πέσει ο primary, δεν το ξαναστέλνουμε.
                if (!balanceReadFromReplica) {
                    updateReq.setIsReplicate(true);
                    Object newBalanceObj2 = forwardUpdateBalanceToWorker(updateReq);
                    updateReq.setIsReplicate(false);

                    if (newBalanceObj2 instanceof Double) {
                        System.out.println("Balance replicated successfully for player "
                                + playReq.getPlayerId());
                    } else {
                        System.out.println("WARNING: Balance updated on primary, but replication failed for player "
                                + playReq.getPlayerId()
                                + ". Response: " + newBalanceObj2);
                    }
                } else {
                    System.out.println("Balance updated on replica for player "
                            + playReq.getPlayerId()
                            + " because the primary player worker was unavailable.");
                }

                System.out.println("Game finished. Payout: " + payout
                        + " | New Balance = " + newBalance
                        + " | selectedIndex = " + playResult.getSelectedIndex()
                        + " | jackpot = " + playResult.isJackpot());

                out.writeObject(playResult.withNewBalance(newBalance));
                out.flush();
                return;
            }

            // -------------------- CASE 8: SHOW BALANCE --------------------
            if (req instanceof ShowBalanceRequest) {
                ShowBalanceRequest balanceReq = (ShowBalanceRequest) req;

                System.out.println("Master received show balance request for player: "+ balanceReq.getPlayerId());

                Object workerResponse = forwardShowBalanceToWorker(balanceReq);

                if (workerResponse != null) {
                    out.writeObject(workerResponse);
                } else {
                    balanceReq.setIsReplicate(true);
                    Object workerResponse2 = forwardShowBalanceToWorker(balanceReq);
                    if(workerResponse2 != null){
                        out.writeObject(workerResponse2);
                    }
                    else{
                        out.writeObject("FAILED_TO_GET_BALANCE");
                    }                    
                }

                out.flush();
                return;
            }

            // -------------------- CASE 9: ADD BALANCE --------------------
            if (req instanceof AddBalanceRequest) {
                AddBalanceRequest addReq = (AddBalanceRequest) req;

                System.out.println("Received add balance request:");
                System.out.println("Player = " + addReq.getPlayerId());
                System.out.println("Tokens = " + addReq.getTokens());

                addReq.setIsReplicate(false);
                Object workerResponse = forwardAddBalanceToWorker(addReq);

                if (workerResponse instanceof Double) {
                    addReq.setIsReplicate(true);
                    Object replicaResponse = forwardAddBalanceToWorker(addReq);
                    addReq.setIsReplicate(false);

                    if (replicaResponse instanceof Double) {
                        System.out.println("Player " + addReq.getPlayerId()
                                + " balance replicate updated!");
                        out.writeObject(workerResponse);
                    } else {
                        System.out.println("WARNING: Balance was updated on primary, but replication failed for player "
                                + addReq.getPlayerId()
                                + ". Response: " + replicaResponse);
                        out.writeObject("ADD_BALANCE_UPDATED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary player worker unavailable while adding balance for "
                            + addReq.getPlayerId() + ". Trying successor replica...");

                    addReq.setIsReplicate(true);
                    Object replicaResponse = forwardAddBalanceToWorker(addReq);
                    addReq.setIsReplicate(false);

                    if (replicaResponse instanceof Double) {
                        out.writeObject(replicaResponse);
                    } else {
                        out.writeObject("FAILED_TO_ADD_BALANCE: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("PLAYER_BALANCE_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("PLAYER_BALANCE_NOT_FOUND");

                } else {
                    out.writeObject("FAILED_TO_ADD_BALANCE: " + workerResponse);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 9A: GET FAVORITES --------------------
            if (req instanceof GetFavoritesRequest) {
                GetFavoritesRequest favoritesReq = (GetFavoritesRequest) req;

                System.out.println("Master received get favorites request for player: "
                        + favoritesReq.getPlayerId());

                favoritesReq.setIsReplicate(false);
                Object workerResponse = forwardGetFavoritesToWorker(favoritesReq);

                if (workerResponse instanceof Set<?>) {
                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary player worker unavailable while getting favorites for "
                            + favoritesReq.getPlayerId() + ". Trying successor replica...");

                    favoritesReq.setIsReplicate(true);
                    Object replicaResponse = forwardGetFavoritesToWorker(favoritesReq);
                    favoritesReq.setIsReplicate(false);

                    if (replicaResponse instanceof Set<?>) {
                        out.writeObject(replicaResponse);
                    } else {
                        out.writeObject("FAILED_TO_GET_FAVORITES: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else {
                    out.writeObject(workerResponse);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 9B: FAVORITE GAME --------------------
            if (req instanceof FavoriteGameRequest) {
                FavoriteGameRequest favoriteReq = (FavoriteGameRequest) req;

                System.out.println("Master received favorite request:");
                System.out.println("Player = " + favoriteReq.getPlayerId());
                System.out.println("Game = " + favoriteReq.getGameName());
                System.out.println("Favorite = " + favoriteReq.shouldBeFavorite());

                favoriteReq.setIsReplicate(false);
                Object workerResponse = forwardFavoriteGameToWorker(favoriteReq);

                if (isFavoriteResponse(workerResponse)) {
                    favoriteReq.setIsReplicate(true);
                    Object replicaResponse = forwardFavoriteGameToWorker(favoriteReq);
                    favoriteReq.setIsReplicate(false);

                    if (!isFavoriteResponse(replicaResponse)) {
                        System.out.println("WARNING: Favorite was updated on primary, but replication failed for player "
                                + favoriteReq.getPlayerId()
                                + ". Response: " + replicaResponse);
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary player worker unavailable while updating favorite for "
                            + favoriteReq.getPlayerId() + ". Trying successor replica...");

                    favoriteReq.setIsReplicate(true);
                    Object replicaResponse = forwardFavoriteGameToWorker(favoriteReq);
                    favoriteReq.setIsReplicate(false);

                    if (isFavoriteResponse(replicaResponse)) {
                        out.writeObject(replicaResponse);
                    } else {
                        out.writeObject("FAILED_TO_UPDATE_FAVORITE: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else {
                    out.writeObject(workerResponse);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 10: RATE GAME --------------------
            if (req instanceof RateRequest) {
                RateRequest rateReq = (RateRequest) req;

                System.out.println("Received rate game request:");
                System.out.println("Player = " + rateReq.getPlayerId());
                System.out.println("Game = " + rateReq.getGameName());
                System.out.println("Rating = " + rateReq.getRating());

                rateReq.setIsReplicate(false);
                Object workerResponse = forwardRateToWorker(rateReq);

                if (workerResponse instanceof Double) {
                    rateReq.setIsReplicate(true);
                    Object replicaResponse = forwardRateToWorker(rateReq);
                    rateReq.setIsReplicate(false);

                    if (replicaResponse instanceof Double) {
                        System.out.println("Game " + rateReq.getGameName()
                                + " rate replicate updated!");
                        out.writeObject(workerResponse);
                    } else {
                        System.out.println("WARNING: Rating was updated on primary, but replication failed for game "
                                + rateReq.getGameName()
                                + ". Response: " + replicaResponse);
                        out.writeObject("RATE_UPDATED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while rating "
                            + rateReq.getGameName() + ". Trying successor replica...");

                    rateReq.setIsReplicate(true);
                    Object replicaResponse = forwardRateToWorker(rateReq);
                    rateReq.setIsReplicate(false);

                    if (replicaResponse instanceof Double) {
                        out.writeObject(replicaResponse);
                    } else {
                        out.writeObject("FAILED_TO_RATE_GAME: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("Game not found".equals(workerResponse) || "GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");

                } else {
                    out.writeObject("FAILED_TO_RATE_GAME: " + workerResponse);
                }

                out.flush();
                return;
            }
            //// -------------------- CASE 11: SHOW_PROFIT_PER_PLAYER --------------------

            if (req instanceof PlayerProfitRequest) {
                PlayerProfitRequest request = (PlayerProfitRequest) req;
            
                Object response = sendProfitRequestToAllWorkers(request);
            
                if (response == null) {
                    out.writeObject("Failed to contact worker");
                } else {
                    out.writeObject(response);
                }
            
                out.flush();
                return;
            }

            // -------------------- CASE 12: UPDATE A GAME'S RISK --------------------
            if (req instanceof UpdateRiskRequest) {
                UpdateRiskRequest updateReq = (UpdateRiskRequest) req;

                System.out.println("Master received update risk request for: "
                        + updateReq.getGameName());

                updateReq.setIsReplicate(false);
                Object workerResponse = forwardRiskToWorker(updateReq);

                if (workerResponse instanceof String
                        && ((String) workerResponse).startsWith("Risk of game '")) {

                    updateReq.setIsReplicate(true);
                    Object replicaResponse = forwardRiskToWorker(updateReq);
                    updateReq.setIsReplicate(false);

                    if ("REPLICATE_GAME_RISK_UPDATED".equals(replicaResponse)) {
                        System.out.println("Game " + updateReq.getGameName()
                                + " risk replicate updated!");
                        out.writeObject(workerResponse);
                    } else {
                        System.out.println("WARNING: Risk was updated on primary, but replication failed for game "
                                + updateReq.getGameName()
                                + ". Response: " + replicaResponse);
                        out.writeObject("RISK_UPDATED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while updating risk for "
                            + updateReq.getGameName() + ". Trying successor replica...");

                    updateReq.setIsReplicate(true);
                    Object replicaResponse = forwardRiskToWorker(updateReq);
                    updateReq.setIsReplicate(false);

                    if ("REPLICATE_GAME_RISK_UPDATED".equals(replicaResponse)) {
                        out.writeObject("RISK_UPDATED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else {
                        out.writeObject("FAILED_TO_UPDATE_RISK: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");

                } else if ("INVALID_RISK_LEVEL".equals(workerResponse)) {
                    out.writeObject("INVALID_RISK_LEVEL");

                } else {
                    out.writeObject("FAILED_TO_UPDATE_RISK: " + workerResponse);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 13: CHANGE A GAME'S MINBET OR MAXBET --------------------
            if (req instanceof ChangeBetRequest) {
                ChangeBetRequest betReq = (ChangeBetRequest) req;

                System.out.println("Master received <update bet> request for: "
                        + betReq.getGameName());

                betReq.setIsReplicate(false);
                Object workerResponse = sendNewBetRequestToWorker(betReq);

                if (workerResponse instanceof String
                        && ((String) workerResponse).startsWith("Bet of game '")) {

                    betReq.setIsReplicate(true);
                    Object replicaResponse = sendNewBetRequestToWorker(betReq);
                    betReq.setIsReplicate(false);

                    if ("REPLICATE_GAME_BET_UPDATED".equals(replicaResponse)) {
                        System.out.println("Game " + betReq.getGameName()
                                + " bet replicate updated!");
                        out.writeObject(workerResponse);
                    } else {
                        System.out.println("WARNING: Bet limits were updated on primary, but replication failed for game "
                                + betReq.getGameName()
                                + ". Response: " + replicaResponse);
                        out.writeObject("BET_UPDATED_ON_PRIMARY_BUT_REPLICATION_FAILED: "
                                + replicaResponse);
                    }

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while updating bet limits for "
                            + betReq.getGameName() + ". Trying successor replica...");

                    betReq.setIsReplicate(true);
                    Object replicaResponse = sendNewBetRequestToWorker(betReq);
                    betReq.setIsReplicate(false);

                    if ("REPLICATE_GAME_BET_UPDATED".equals(replicaResponse)) {
                        out.writeObject("BET_UPDATED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else {
                        out.writeObject("FAILED_TO_UPDATE_BET: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");

                } else if ("MaxBet must be >= MinBet ".equals(workerResponse)) {
                    out.writeObject("MaxBet must be >= MinBet ");

                } else {
                    out.writeObject("FAILED_TO_UPDATE_BET: " + workerResponse);
                }

                out.flush();
                return;
            }

            //// -------------------- CASE 14: SHOW PROFIT PER GAME --------------------
            if (req instanceof GameProfitRequest) {
                GameProfitRequest request = (GameProfitRequest) req;
            
                Object response = sendGameProfitRequestToAllWorkers(request);
            
                if (response == null) {
                    out.writeObject("Failed to contact worker");
                } else {
                    out.writeObject(response);
                }
            
                out.flush();
                return;
            }




            out.writeObject("Unsupported request type: " +
                    (req == null ? "null" : req.getClass().getName()));
            out.flush();

        } catch (EOFException | SocketTimeoutException e) {
            // Plain TCP health check or client disconnected before sending a Java object.
        } catch (IOException e) {
            e.printStackTrace();
        } catch (ClassNotFoundException e) {
            e.printStackTrace();
        } finally {
            try {
                if (in != null) in.close();
                if (out != null) out.close();
                if (connection != null) connection.close();
            } catch (IOException ioException) {
                ioException.printStackTrace();
            }
        }
    }

    // Στέλνει register request στον worker που αντιστοιχεί στο username
    private boolean isMinesGameName(String gameName) {
        return gameName != null && gameName.toLowerCase(Locale.US).contains("mines");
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

    private MinesPlayResponse copyMinesResponse(MinesPlayResponse source, boolean success,
                                                String message, double newBalance) {
        return new MinesPlayResponse(
                success,
                message,
                source.getPlayerId(),
                source.getGameName(),
                source.getBetAmount(),
                source.getBoxesToOpen(),
                source.getOpenedIndexes(),
                source.getOpenedMultipliers(),
                source.isHitMine(),
                source.getFinalMultiplier(),
                source.getPayout(),
                newBalance
        );
    }

    private void handleMinesPlayRequest(PlayRequest minesReq) throws IOException {
        System.out.println("Mines play request received...");
        System.out.println("Player = " + minesReq.getPlayerId());
        System.out.println("Game = " + minesReq.getGameName());
        System.out.println("Amount = " + minesReq.getAmount());
        System.out.println("boxesToOpen = " + minesReq.getBoxesToOpen());

        if (minesReq.getBoxesToOpen() < 1 || minesReq.getBoxesToOpen() > 10) {
            out.writeObject(buildMinesResponse(false, "INVALID_BOXES_TO_OPEN", minesReq,
                    new int[0], new double[0], false, 0.0, 0.0, 0.0));
            out.flush();
            return;
        }

        ShowBalanceRequest balanceReq = new ShowBalanceRequest(minesReq.getPlayerId());
        Object balanceObj = forwardShowBalanceToWorker(balanceReq);
        boolean balanceReadFromReplica = false;

        if (balanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(balanceObj)) {
            System.out.println("Primary player worker did not return balance. Trying successor replica...");

            balanceReq.setIsReplicate(true);
            balanceObj = forwardShowBalanceToWorker(balanceReq);
            balanceReq.setIsReplicate(false);

            balanceReadFromReplica = true;
        }

        if (!(balanceObj instanceof Double)) {
            out.writeObject(buildMinesResponse(false, "FAILED_TO_GET_BALANCE", minesReq,
                    new int[0], new double[0], false, 0.0, 0.0, 0.0));
            out.flush();
            return;
        }

        double balance = (Double) balanceObj;

        if (balance < minesReq.getAmount()) {
            out.writeObject(buildMinesResponse(false, "INSUFFICIENT_FUNDS", minesReq,
                    new int[0], new double[0], false, 0.0, 0.0, balance));
            out.flush();
            return;
        }

        minesReq.setIsReplicate(false);
        Object minesResponseObj = sendToRoutedWorker(
                minesReq.getGameName(),
                minesReq,
                "Master forwarding Mines play request for game '" + minesReq.getGameName() + "' to worker "
        );

        boolean playExecutedOnReplica = false;

        if (minesResponseObj == null) {
            System.out.println("Primary game worker did not execute Mines play. Trying successor replica...");

            minesReq.setIsReplicate(true);
            minesResponseObj = sendToSuccessorWorker(
                    minesReq.getGameName(),
                    minesReq,
                    "Master forwarding Mines play request for game '" + minesReq.getGameName() + "' to successor worker "
            );
            minesReq.setIsReplicate(false);

            playExecutedOnReplica = true;
        }

        if (!(minesResponseObj instanceof MinesPlayResponse)) {
            out.writeObject(buildMinesResponse(false, "MINES_PLAY_FAILED", minesReq,
                    new int[0], new double[0], false, 0.0, 0.0, balance));
            out.flush();
            return;
        }

        MinesPlayResponse minesResponse = (MinesPlayResponse) minesResponseObj;

        if (!minesResponse.isSuccess()) {
            if (!playExecutedOnReplica && "GAME_NOT_FOUND".equals(minesResponse.getMessage())) {
                System.out.println("Primary game worker returned GAME_NOT_FOUND for Mines. Trying successor replica...");

                minesReq.setIsReplicate(true);
                minesResponseObj = sendToSuccessorWorker(
                        minesReq.getGameName(),
                        minesReq,
                        "Master forwarding Mines play request for game '" + minesReq.getGameName() + "' to successor worker "
                );
                minesReq.setIsReplicate(false);

                playExecutedOnReplica = true;

                if (minesResponseObj instanceof MinesPlayResponse) {
                    minesResponse = (MinesPlayResponse) minesResponseObj;
                }
            }

            if (!minesResponse.isSuccess()) {
                out.writeObject(copyMinesResponse(minesResponse, false, minesResponse.getMessage(), balance));
                out.flush();
                return;
            }
        }

        double payout = minesResponse.getPayout();

        if (!playExecutedOnReplica) {
            ReplicateBetRequest replicateBetReq = new ReplicateBetRequest(
                    minesReq.getPlayerId(),
                    minesReq.getGameName(),
                    minesReq.getAmount(),
                    payout
            );

            Object replicateBetResponse = forwardReplicateBetToWorker(replicateBetReq);

            if ("BET_REPLICATED".equals(replicateBetResponse)) {
                System.out.println("Mines bet replicated successfully for game "
                        + minesReq.getGameName());
            } else {
                System.out.println("WARNING: Mines bet was stored on primary, but replication failed for game "
                        + minesReq.getGameName()
                        + ". Response: " + replicateBetResponse);
            }
        } else {
            System.out.println("Mines bet executed on replica for game "
                    + minesReq.getGameName()
                    + " because the primary game worker was unavailable.");
        }

        UpdateBalanceRequest updateReq = new UpdateBalanceRequest(
                minesReq.getPlayerId(),
                minesReq.getAmount(),
                payout
        );

        Object newBalanceObj;

        if (balanceReadFromReplica) {
            updateReq.setIsReplicate(true);
            newBalanceObj = forwardUpdateBalanceToWorker(updateReq);
            updateReq.setIsReplicate(false);
        } else {
            updateReq.setIsReplicate(false);
            newBalanceObj = forwardUpdateBalanceToWorker(updateReq);

            if (newBalanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(newBalanceObj)) {
                System.out.println("Primary player worker did not update Mines balance. Trying successor replica...");

                updateReq.setIsReplicate(true);
                newBalanceObj = forwardUpdateBalanceToWorker(updateReq);
                updateReq.setIsReplicate(false);

                balanceReadFromReplica = true;
            }
        }

        if (!(newBalanceObj instanceof Double)) {
            out.writeObject(copyMinesResponse(minesResponse, false, "FAILED_TO_UPDATE_BALANCE", balance));
            out.flush();
            return;
        }

        double newBalance = (Double) newBalanceObj;

        if (!balanceReadFromReplica) {
            updateReq.setIsReplicate(true);
            Object replicaBalanceResponse = forwardUpdateBalanceToWorker(updateReq);
            updateReq.setIsReplicate(false);

            if (replicaBalanceResponse instanceof Double) {
                System.out.println("Mines balance replicated successfully for player "
                        + minesReq.getPlayerId());
            } else {
                System.out.println("WARNING: Mines balance updated on primary, but replication failed for player "
                        + minesReq.getPlayerId()
                        + ". Response: " + replicaBalanceResponse);
            }
        } else {
            System.out.println("Mines balance updated on replica for player "
                    + minesReq.getPlayerId()
                    + " because the primary player worker was unavailable.");
        }

        System.out.println("openedIndexes = " + java.util.Arrays.toString(minesResponse.getOpenedIndexes()));
        System.out.println("openedMultipliers = " + java.util.Arrays.toString(minesResponse.getOpenedMultipliers()));
        System.out.println("hitMine = " + minesResponse.isHitMine());
        System.out.println("payout = " + payout);
        System.out.println("newBalance = " + newBalance);

        out.writeObject(copyMinesResponse(minesResponse, true, "MINES_PLAY_OK", newBalance));
        out.flush();
    }

    private Object forwardRegisterToWorker(RegisterRequest request) {
        String username = request.getUsername();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(username, request,
                "Master forwarding register request for username '" + username + "' to successor worker ");
        }
        return sendToRoutedWorker(username, request,
                "Master forwarding register request for username '" + username + "' to worker ");
    }

    // Στέλνει login request στον worker που αντιστοιχεί στο username
    private Object forwardLoginToWorker(LoginRequest request) {
        String username = request.getUsername();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(username, request,
                "Master forwarding login request for username '" + username + "' to successor worker ");
        }
        return sendToRoutedWorker(username, request,
                "Master forwarding login request for username '" + username + "' to worker ");
    }

    // Στέλνει request στον Reducer και επιστρέφει το τελικό response
    private Object queryReducer(Object request) {
        return new Client(
                RuntimeConfig.getReducerHost(),
                RuntimeConfig.getReducerPort()
        ).sendAndReceive(request);
    }

        // Βρίσκει τον primary worker με βάση το routeKey
    private int getPrimaryWorkerIndex(String routeKey) {
        return Math.floorMod(routeKey.hashCode(), MasterServer.getNumberOfWorkers());
    }

    // Βρίσκει τον successor του primary worker κυκλικά
    private int getSuccessorWorkerIndex(String routeKey) {
        int primaryIndex = getPrimaryWorkerIndex(routeKey);
        return (primaryIndex + 1) % MasterServer.getNumberOfWorkers();
    }

    private int getSuccessorIndex(int workerIndex) {
        return (workerIndex + 1) % MasterServer.getNumberOfWorkers();
    }
    
    private int getPredecessorIndex(int workerIndex) {
        return (workerIndex - 1 + MasterServer.getNumberOfWorkers()) % MasterServer.getNumberOfWorkers();
    }

    // Στέλνει request στον primary worker που αντιστοιχεί στο routeKey
    private Object sendToRoutedWorker(String routeKey, Object request, String logPrefix) {
        return sendToWorkerAtIndex(getPrimaryWorkerIndex(routeKey), request, logPrefix);
    }

    // Στέλνει request στον successor worker του primary που αντιστοιχεί στο routeKey
    private Object sendToSuccessorWorker(String routeKey, Object request, String logPrefix) {
        return sendToWorkerAtIndex(getSuccessorWorkerIndex(routeKey), request, logPrefix);
    }

    // Στέλνει request σε συγκεκριμένο worker index
    private Object sendToWorkerAtIndex(int idx, Object request, String logPrefix) {
        String host = MasterServer.getWorkerHosts().get(idx);
        int port = MasterServer.getWorkerPorts().get(idx);

        log(logPrefix + idx + " (" + host + ":" + port + ")");
        return new Client(host, port).sendAndReceive(request);
    }

    private Object forwardRecoverToWorker(RecoveryRequest request){
        int successorIndex = (request.getWorkerIndex() + 1) % MasterServer.getNumberOfWorkers();
        return sendToWorkerAtIndex(successorIndex,request,
            "Master forwarding recovery request to successor worker");
    }

    private Object forwardRecoverToPredecessorWorker(RecoveryRequest request){
        int predecessorIndex = getPredecessorIndex(request.getWorkerIndex());
        return sendToWorkerAtIndex(predecessorIndex,request,
            "Master forwarding recovery request to predecessor worker");
    }

    // Στέλνει enable request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardEnableToWorker(EnableGameRequest request) {
        String gameName = request.getGameName();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(gameName, request,
                "Master forwarding enable request for '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, request,
                "Master forwarding enable request for '" + gameName + "' to worker ");
    }

    // Στέλνει νέο game στον σωστό worker ή successor worker για αποθήκευση
    private Object forwardGameToWorker(Game game) {
        String gameName = game.getGameName();
        if(game.getIsReplicate()){
            return sendToSuccessorWorker(gameName, game,
                "Master forwarding game '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, game,
                "Master forwarding game '" + gameName + "' to worker ");
    }

    // Στέλνει remove game request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRemoveGameToWorker(RemoveGameRequest request){
        String gameName = request.getGameName();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(gameName, request,
                "Master forwarding remove request for '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, request,
                "Master forwarding remove request for '" + gameName + "' to worker ");
    }

    // Στέλνει showBalance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardShowBalanceToWorker(ShowBalanceRequest request) {
        String playerId = request.getPlayerId();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(playerId, request,
                "Master forwarding showBalance for player '" + playerId + "' to successor worker ");
        }
        return sendToRoutedWorker(playerId, request,
                "Master forwarding showBalance for player '" + playerId + "' to worker ");
    }

    // Στέλνει addBalance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardAddBalanceToWorker(AddBalanceRequest request) {
        String playerId = request.getPlayerId();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(playerId, request,
                "Master forwarding addBalance for player '" + playerId + "' to successor worker ");
        }
        return sendToRoutedWorker(playerId, request,
                "Master forwarding addBalance for player '" + playerId + "' to worker ");
    }

    // Στέλνει player profit request σε όλους τους workers και παίρνει το τελικό reduce result
    private Object forwardFavoriteGameToWorker(FavoriteGameRequest request) {
        String playerId = request.getPlayerId();
        if (playerId == null || playerId.trim().isEmpty()) {
            return "PLAYER_NOT_FOUND";
        }

        String routeKey = playerId.trim();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(routeKey, request,
                "Master forwarding favorite update for player '" + routeKey + "' to successor worker ");
        }
        return sendToRoutedWorker(routeKey, request,
                "Master forwarding favorite update for player '" + routeKey + "' to worker ");
    }

    private Object forwardGetFavoritesToWorker(GetFavoritesRequest request) {
        String playerId = request.getPlayerId();
        if (playerId == null || playerId.trim().isEmpty()) {
            return "PLAYER_NOT_FOUND";
        }

        String routeKey = playerId.trim();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(routeKey, request,
                "Master forwarding get favorites for player '" + routeKey + "' to successor worker ");
        }
        return sendToRoutedWorker(routeKey, request,
                "Master forwarding get favorites for player '" + routeKey + "' to worker ");
    }

    private boolean isFavoriteResponse(Object response) {
        return "FAVORITE_ADDED".equals(response) || "FAVORITE_REMOVED".equals(response);
    }

    private Object sendProfitRequestToAllWorkers(PlayerProfitRequest originalReq) {
        String jobId = getNextJobId();
        int numberOfWorkers = MasterServer.getNumberOfWorkers();
    
        for (int workerIndex = 0; workerIndex < numberOfWorkers; workerIndex++) {
    
            PlayerProfitRequest request = new PlayerProfitRequest(originalReq.getPlayerId());
            request.setJobId(jobId);
            request.setIsReplicate(false);
    
            String host = MasterServer.getWorkerHosts().get(workerIndex);
            int port = MasterServer.getWorkerPorts().get(workerIndex);
    
            System.out.println("Master forwarding player profit request to Worker "
                    + workerIndex + " jobId=" + jobId);
    
            Client client = new Client(host, port);
            Object workerResponse = client.sendAndReceive(request);
    
            if (Boolean.TRUE.equals(workerResponse)) {
                continue;
            }
    
            System.out.println("Primary worker " + workerIndex
                    + " did not respond correctly. Trying successor...");
    
            int successorIndex = (workerIndex + 1) % numberOfWorkers;
    
            PlayerProfitRequest replicaRequest = new PlayerProfitRequest(originalReq.getPlayerId());
            replicaRequest.setJobId(jobId);
            replicaRequest.setIsReplicate(true);
    
            String successorHost = MasterServer.getWorkerHosts().get(successorIndex);
            int successorPort = MasterServer.getWorkerPorts().get(successorIndex);
    
            System.out.println("Master forwarding player profit request for logical worker "
                    + workerIndex + " to successor worker "
                    + successorIndex + " (" + successorHost + ":" + successorPort
                    + ") for jobId=" + jobId);
    
            Client successorClient = new Client(successorHost, successorPort);
            Object successorResponse = successorClient.sendAndReceive(replicaRequest);
    
            if (!Boolean.TRUE.equals(successorResponse)) {
                System.out.println("Failed to contact both primary worker "
                        + workerIndex + " and successor worker " + successorIndex);
    
                return null;
            }
        }
    
        Object reducerResponse = queryReducer(new ReducerRequest(jobId));
    
        if (reducerResponse instanceof Double) {
            return reducerResponse;
        }
    
        return null;
    }

    // Στέλνει search request σε όλους τους workers και επιστρέφει το merged αποτέλεσμα
    private Object forwardSearchToAllWorkers(SearchRequest originalRequest) {
        String jobId = getNextJobId();
    
        SearchRequest request = new SearchRequest(
                originalRequest.getPlayerId(),
                originalRequest.getProviderName(),
                originalRequest.getMinStars(),
                originalRequest.getRiskLevel(),
                originalRequest.getBetCategory()
        );
    
        request.setJobId(jobId);
    
        int numberOfWorkers = MasterServer.getNumberOfWorkers();
    
        for (int workerIndex = 0; workerIndex < numberOfWorkers; workerIndex++) {
    
            // Κάθε logical worker ξεκινάει πάντα ως primary search
            request.setIsReplicate(false);
    
            String host = MasterServer.getWorkerHosts().get(workerIndex);
            int port = MasterServer.getWorkerPorts().get(workerIndex);
    
            System.out.println("Master forwarding search request to primary worker "
                    + workerIndex + " (" + host + ":" + port + ") for jobId=" + jobId);
    
            Client client = new Client(host, port);
            Object workerResponse = client.sendAndReceive(request);
    
            if (Boolean.TRUE.equals(workerResponse)) {
                continue;
            }
    
            System.out.println("Primary worker " + workerIndex
                    + " did not respond correctly. Trying successor...");
    
            int successorIndex = (workerIndex + 1) % numberOfWorkers;
    
            String successorHost = MasterServer.getWorkerHosts().get(successorIndex);
            int successorPort = MasterServer.getWorkerPorts().get(successorIndex);
    
            request.setIsReplicate(true);
    
            System.out.println("Master forwarding search request for logical worker "
                    + workerIndex + " to successor worker "
                    + successorIndex + " (" + successorHost + ":" + successorPort
                    + ") for jobId=" + jobId);
    
            Client successorClient = new Client(successorHost, successorPort);
            Object successorResponse = successorClient.sendAndReceive(request);
    
            request.setIsReplicate(false);
    
            if (!Boolean.TRUE.equals(successorResponse)) {
                System.out.println("Failed to contact both primary worker "
                        + workerIndex + " and successor worker " + successorIndex);
    
                return null;
            }
        }
    
        request.setIsReplicate(false);
    
        Object reducerResponse = queryReducer(new SearchReducerRequest(jobId));
    
        if (reducerResponse instanceof List<?>) {
            return reducerResponse;
        }
    
        return null;
    }

    // Στέλνει rate request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRateToWorker(RateRequest request) {
        String gameName = request.getGameName();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(gameName, request,
                "Master forwarding rate request for '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, request,
                "Master forwarding rate request for '" + gameName + "' to worker ");
    }

    // Στέλνει risk update request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRiskToWorker(UpdateRiskRequest request) {
        String gameName = request.getGameName();
        if(request.getIsReplicate()){
            return sendToSuccessorWorker(gameName, request,
                "Master forwarding update risk request for '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, request,
                "Master forwarding update risk request for '" + gameName + "' to worker ");
    }

    // Στέλνει request αλλαγής bet limits στον worker του συγκεκριμένου game
    private Object sendNewBetRequestToWorker(ChangeBetRequest req) {
        String gameName = req.getGameName();
        if(req.getIsReplicate()){
            return sendToSuccessorWorker(gameName, req,
                "Master forwarding update bet request for '" + gameName + "' to successor worker ");
        }
        return sendToRoutedWorker(gameName, req,
                "Master forwarding update bet request for '" + gameName + "' to worker ");
    }

    // Στέλνει game profit request σε όλους τους workers και παίρνει το reduce αποτέλεσμα
    private Object sendGameProfitRequestToAllWorkers(GameProfitRequest originalReq) {
        String jobId = getNextJobId();
        int numberOfWorkers = MasterServer.getNumberOfWorkers();
    
        for (int workerIndex = 0; workerIndex < numberOfWorkers; workerIndex++) {
    
            GameProfitRequest request = new GameProfitRequest(originalReq.getProviderName());
            request.setJobId(jobId);
            request.setIsReplicate(false);
    
            String host = MasterServer.getWorkerHosts().get(workerIndex);
            int port = MasterServer.getWorkerPorts().get(workerIndex);
    
            System.out.println("Master forwarding game profit request to Worker "
                    + workerIndex + " for jobId=" + jobId);
    
            Client client = new Client(host, port);
            Object workerResponse = client.sendAndReceive(request);
    
            if (Boolean.TRUE.equals(workerResponse)) {
                continue;
            }
    
            System.out.println("Primary worker " + workerIndex
                    + " did not respond correctly. Trying successor...");
    
            int successorIndex = (workerIndex + 1) % numberOfWorkers;
    
            GameProfitRequest replicaRequest = new GameProfitRequest(originalReq.getProviderName());
            replicaRequest.setJobId(jobId);
            replicaRequest.setIsReplicate(true);
    
            String successorHost = MasterServer.getWorkerHosts().get(successorIndex);
            int successorPort = MasterServer.getWorkerPorts().get(successorIndex);
    
            System.out.println("Master forwarding game profit request for logical worker "
                    + workerIndex + " to successor worker "
                    + successorIndex + " (" + successorHost + ":" + successorPort
                    + ") for jobId=" + jobId);
    
            Client successorClient = new Client(successorHost, successorPort);
            Object successorResponse = successorClient.sendAndReceive(replicaRequest);
    
            if (!Boolean.TRUE.equals(successorResponse)) {
                System.out.println("Failed to contact both primary worker "
                        + workerIndex + " and successor worker " + successorIndex);
    
                return null;
            }
        }
    
        Object reducerResponse = queryReducer(new GameProfitReducerRequest(jobId));
    
        if (reducerResponse instanceof GameProfitResult) {
            return reducerResponse;
        }
    
        return null;
    }

    // Στέλνει Replicate Bet request στον successor worker του συγκεκριμένου game
    private Object forwardReplicateBetToWorker(ReplicateBetRequest request) {
        String gameName = request.getGameName();
    
        return sendToSuccessorWorker(gameName, request,
                "Master forwarding replicated bet for '" + gameName + "' to successor worker ");
    }
    
    // Στέλνει Update balance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardUpdateBalanceToWorker(UpdateBalanceRequest request) {
        String playerId = request.getPlayerId();
    
        if (request.getIsReplicate()) {
            return sendToSuccessorWorker(playerId, request,
                    "Master forwarding replicated balance update for player '" + playerId + "' to successor worker ");
        }
    
        return sendToRoutedWorker(playerId, request,
                "Master forwarding balance update for player '" + playerId + "' to worker ");
    }

    // Παράγει globally unique jobId για MapReduce requests.
    // Είναι ασφαλές και όταν τρέχουν πολλοί active Masters ταυτόχρονα.
    private static String getNextJobId() {
        return GenerateJobIDs.generate();
    }

}
