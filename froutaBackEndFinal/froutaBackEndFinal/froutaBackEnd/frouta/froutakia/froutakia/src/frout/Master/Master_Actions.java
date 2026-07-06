package frout.Master;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.IOException;
import java.io.EOFException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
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

    private interface ResponseValidator {
        boolean isValid(Object response);
    }

    private static class WorkerResponse {
        private final int workerIndex;
        private final Object response;

        private WorkerResponse(int workerIndex, Object response) {
            this.workerIndex = workerIndex;
            this.response = response;
        }
    }

    public Master_Actions(Socket connection, String masterId) {
        this.connection = connection;
        this.masterId = masterId;
    }

    private void log(String message) {
        System.out.println("[Master " + masterId + "] " + message);
    }

    private void setReplicaOwnerIndexIfSupported(Object request, int ownerIndex) {
        if (request == null) {
            return;
        }

        try {
            request.getClass()
                    .getMethod("setReplicaOwnerIndex", int.class)
                    .invoke(request, ownerIndex);
        } catch (NoSuchMethodException ignored) {
            // Some non-replicated helper messages do not carry replica ownership.
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "Failed to set replicaOwnerIndex=" + ownerIndex
                            + " on " + request.getClass().getName(),
                    e
            );
        }
    }

    private void setIsReplicateIfSupported(Object request, boolean isReplicate) {
        if (request == null) {
            return;
        }

        try {
            request.getClass()
                    .getMethod("setIsReplicate", boolean.class)
                    .invoke(request, isReplicate);
        } catch (NoSuchMethodException ignored) {
            // Some helper messages are replica-only and do not carry this flag.
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "Failed to set isReplicate=" + isReplicate
                            + " on " + request.getClass().getName(),
                    e
            );
        }
    }

    private void clearReplicaRoutingIfSupported(Object request) {
        setIsReplicateIfSupported(request, false);
        setReplicaOwnerIndexIfSupported(request, -1);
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
                    Rebuild every replica bucket this worker should hold.

                    Ο recovering worker πρέπει να κρατάει replica των primary δεδομένων
                    Recovery still succeeds if some replica owners are unavailable.
                */
                recoveredData.setRecovered(false);

                Object completedRecoveryResponse = finalizeRecoveredWorkerData(recoveredData);

                if (!(completedRecoveryResponse instanceof RecoveryRequest)) {
                    System.out.println("Something went wrong while recovering replicated data");
                    out.writeObject("RECOVERY_FAILED");
                    out.flush();
                    return;
                }

                RecoveryRequest finalRecoveredData = (RecoveryRequest) completedRecoveryResponse;

                if (!finalRecoveredData.getRecovered()) {
                    System.out.println("Recovery did not return valid replicated bucket data");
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


            // -------------------- CASE 0B: MANAGER GAME STATUSES --------------------
            // Manager-only. Games are sharded across workers, so ask every worker for the
            // status of the requested names and merge: a real ACTIVE/INACTIVE answer from the
            // owning worker wins over the NOT_ADDED that non-owning workers report.
            if (req instanceof ManagerListGameStatusesRequest) {
                ManagerListGameStatusesRequest statusReq = (ManagerListGameStatusesRequest) req;

                java.util.Map<String, String> merged = new java.util.HashMap<>();
                for (String name : statusReq.getGameNames()) {
                    merged.put(name, "NOT_ADDED");
                }

                int numberOfWorkers = MasterServer.getNumberOfWorkers();
                for (int i = 0; i < numberOfWorkers; i++) {
                    Object workerResponse = sendToWorkerAtIndex(i, statusReq,
                            "Master forwarding manager game-status request to worker ");

                    if (workerResponse instanceof java.util.Map<?, ?>) {
                        for (java.util.Map.Entry<?, ?> entry : ((java.util.Map<?, ?>) workerResponse).entrySet()) {
                            if (entry.getKey() instanceof String && entry.getValue() instanceof String) {
                                String name = (String) entry.getKey();
                                String status = (String) entry.getValue();
                                if (!"NOT_ADDED".equals(status)) {
                                    merged.put(name, status);
                                }
                            }
                        }
                    }
                }

                out.writeObject(merged);
                out.flush();
                return;
            }


            // -------------------- CASE 1: REGISTER PLAYER --------------------
            if (req instanceof RegisterRequest) {
                RegisterRequest registerReq = (RegisterRequest) req;

                System.out.println("Master received register request for username: "
                        + registerReq.getUsername());

                int primaryIndex = getPrimaryWorkerIndex(registerReq.getUsername());
                registerReq.setIsReplicate(false);
                Object workerResponse = forwardRegisterToWorker(registerReq);

                if (workerResponse instanceof AuthResponse
                        && ((AuthResponse) workerResponse).isSuccess()) {

                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            registerReq,
                            "Master forwarding register request for username '"
                                    + registerReq.getUsername() + "' to successor worker ",
                            response -> response instanceof AuthResponse
                                    && ((AuthResponse) response).isSuccess()
                    );

                    if (replicated) {
                        System.out.println("Player " + registerReq.getUsername()
                                + " replicated successfully to configured successors!");
                    } else {
                        System.out.println("WARNING: Player " + registerReq.getUsername()
                                + " registered on primary, but no successor replica accepted it.");
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse instanceof AuthResponse) {
                    out.writeObject(workerResponse);

                } else {
                    System.out.println("Primary worker unavailable while registering "
                            + registerReq.getUsername()
                            + ". Trying configured successor replicas...");

                    Object workerResponse2 = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            registerReq,
                            "Master forwarding register request for username '"
                                    + registerReq.getUsername() + "' to successor worker ",
                            response -> response instanceof AuthResponse
                    );

                    if (workerResponse2 instanceof AuthResponse) {
                        out.writeObject(workerResponse2);
                    } else {
                        out.writeObject(new AuthResponse(false,
                                "Failed to contact worker for register",
                                null,
                                registerReq.getUsername()));
                    }
                }

                out.flush();
                return;
            }

            // -------------------- CASE 2: LOGIN PLAYER --------------------
            if (req instanceof LoginRequest) {
                LoginRequest loginReq = (LoginRequest) req;

                System.out.println("Master received login request for username: "
                        + loginReq.getUsername());

                loginReq.setIsReplicate(false);
                Object workerResponse = forwardLoginToWorker(loginReq);

                if (workerResponse != null) {
                    out.writeObject(workerResponse);

                } else {
                    System.out.println("Primary worker unavailable while logging in "
                            + loginReq.getUsername()
                            + ". Trying configured successor replicas...");

                    Object workerResponse2 = sendToFirstValidSuccessor(
                            loginReq.getUsername(),
                            loginReq,
                            "Master forwarding login request for username '"
                                    + loginReq.getUsername() + "' to successor worker ",
                            response -> response != null
                    );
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
                int primaryIndex = getPrimaryWorkerIndex(g.getGameName());
                Object workerResponse = forwardGameToWorker(g);

                if ("GAME_ADDED".equals(workerResponse) || "GAME_UPDATED".equals(workerResponse)) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            g,
                            "Master forwarding game '" + g.getGameName() + "' to successor worker ",
                            response -> "GAME_REPLICATED".equals(response)
                                    || "GAME_REPLICATE_ALREADY_EXISTS".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Game " + g.getGameName() + " replicated successfully!");
                    } else {
                        System.out.println("WARNING: Game " + g.getGameName()
                                + " was added on primary, but no successor replica accepted it.");
                    }

                    if ("GAME_UPDATED".equals(workerResponse)) {
                        out.writeObject("Game " + g.getGameName() + " updated successfully!");
                    } else {
                        out.writeObject("Game " + g.getGameName() + " added successfully!");
                    }

                } else if ("GAME_ALREADY_EXISTS".equals(workerResponse)) {
                    out.writeObject("Game " + g.getGameName() + " already exists.");

                } else {
                    System.out.println("Primary worker unavailable while adding game "
                            + g.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            g,
                            "Master forwarding game '" + g.getGameName() + "' to successor worker ",
                            response -> "GAME_REPLICATED".equals(response)
                                    || "GAME_REPLICATE_ALREADY_EXISTS".equals(response)
                    );

                    if ("GAME_REPLICATED".equals(replicaResponse)) {
                        out.writeObject("GAME_ADDED_ON_REPLICA_PRIMARY_UNAVAILABLE");
                    } else if ("GAME_REPLICATE_ALREADY_EXISTS".equals(replicaResponse)) {
                        out.writeObject("Game " + g.getGameName() + " already exists.");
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
                int primaryIndex = getPrimaryWorkerIndex(removeReq.getGameName());
                Object workerResponse = forwardRemoveGameToWorker(removeReq);

                if ("GAME_REMOVED".equals(workerResponse)) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            removeReq,
                            "Master forwarding remove request for '" + removeReq.getGameName()
                                    + "' to successor worker ",
                            response -> "GAME_REPLICATE_REMOVED".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Game " + removeReq.getGameName()
                                + " replicate removed successfully!");
                    } else {
                        System.out.println("WARNING: Game " + removeReq.getGameName()
                                + " was removed on primary, but no successor replica accepted it.");
                    }

                    out.writeObject("Game " + removeReq.getGameName() + " removed successfully!");

                } else if (workerResponse == null) {
                    System.out.println("Primary worker unavailable while removing "
                            + removeReq.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            removeReq,
                            "Master forwarding remove request for '" + removeReq.getGameName()
                                    + "' to successor worker ",
                            response -> "GAME_REPLICATE_REMOVED".equals(response)
                    );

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
                int primaryIndex = getPrimaryWorkerIndex(enableReq.getGameName());
                Object workerResponse = forwardEnableToWorker(enableReq);

                if (Boolean.TRUE.equals(workerResponse)) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            enableReq,
                            "Master forwarding enable request for '" + enableReq.getGameName()
                                    + "' to successor worker ",
                            response -> "GAME_REPLICATE_ENABLED".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Game " + enableReq.getGameName()
                                + " replicate enabled successfully!");
                    } else {
                        System.out.println("WARNING: Game " + enableReq.getGameName()
                                + " was enabled on primary, but no successor replica accepted it.");
                    }

                    out.writeObject("Game " + enableReq.getGameName() + " enabled succesfuly!");

                } else if (workerResponse == null) {
                    System.out.println("Primary worker unavailable while enabling "
                            + enableReq.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            enableReq,
                            "Master forwarding enable request for '" + enableReq.getGameName()
                                    + "' to successor worker ",
                            response -> "GAME_REPLICATE_ENABLED".equals(response)
                    );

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
                int balancePrimaryIndex = getPrimaryWorkerIndex(playReq.getPlayerId());

                Object balanceObj = forwardShowBalanceToWorker(balanceReq);

                boolean balanceReadFromReplica = false;

                if (balanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(balanceObj)) {
                    System.out.println("Primary player worker did not return balance. Trying configured successor replicas...");

                    balanceObj = sendToFirstValidSuccessor(
                            balancePrimaryIndex,
                            balanceReq,
                            "Master forwarding showBalance for player '" + playReq.getPlayerId()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                    );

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
                int playReplicaIndex = -1;
                int gamePrimaryIndex = getPrimaryWorkerIndex(playReq.getGameName());

                if (playResponse == null || "GAME_NOT_FOUND".equals(playResponse)) {
                    System.out.println("Primary game worker did not execute play. Trying configured successor replicas...");

                    WorkerResponse playReplicaResponse = sendToFirstValidSuccessorWithIndex(
                            playReq.getGameName(),
                            playReq,
                            "Master forwarding play request for game '" + playReq.getGameName()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                                    || (response instanceof PlayResponse
                                            && !"GAME_NOT_FOUND".equals(
                                                    ((PlayResponse) response).getMessage()))
                    );

                    playResponse = playReplicaResponse == null ? null : playReplicaResponse.response;
                    playReplicaIndex = playReplicaResponse == null ? -1 : playReplicaResponse.workerIndex;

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
                ReplicateBetRequest replicateBetReq = new ReplicateBetRequest(
                        playReq.getPlayerId(),
                        playReq.getGameName(),
                        playReq.getAmount(),
                        payout
                );

                if (!playExecutedOnReplica) {
                    boolean replicated = replicateToAllSuccessors(
                            gamePrimaryIndex,
                            replicateBetReq,
                            "Master forwarding replicated bet for '" + playReq.getGameName()
                                    + "' to successor worker ",
                            response -> "BET_REPLICATED".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Bet replicated successfully for game "
                                + playReq.getGameName());
                    } else {
                        System.out.println("WARNING: Bet was stored on primary, but replication failed for game "
                                + playReq.getGameName());
                    }
                } else {
                    System.out.println("Bet executed on replica for game "
                            + playReq.getGameName()
                            + " because the primary game worker was unavailable.");

                    if (getSuccessorIndexes(gamePrimaryIndex).size() > 1) {
                        boolean replicated = replicateToAllSuccessorsExcept(
                                gamePrimaryIndex,
                                playReplicaIndex,
                                replicateBetReq,
                                "Master forwarding replicated bet for '" + playReq.getGameName()
                                        + "' to successor worker ",
                                response -> "BET_REPLICATED".equals(response)
                        );

                        if (replicated) {
                            System.out.println("Bet from replica play also replicated to other successors for game "
                                    + playReq.getGameName());
                        } else {
                            System.out.println("WARNING: Bet executed on replica, but no additional successor accepted replication for game "
                                    + playReq.getGameName());
                        }
                    }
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
                    newBalanceObj = sendToAllSuccessorsReturnFirstValid(
                            balancePrimaryIndex,
                            updateReq,
                            "Master forwarding replicated balance update for player '"
                                    + playReq.getPlayerId() + "' to successor worker ",
                            response -> response instanceof Double
                    );
                } else {
                    updateReq.setIsReplicate(false);
                    newBalanceObj = forwardUpdateBalanceToWorker(updateReq);

                    if (newBalanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(newBalanceObj)) {
                        System.out.println("Primary player worker did not update balance. Trying configured successor replicas...");

                        newBalanceObj = sendToAllSuccessorsReturnFirstValid(
                                balancePrimaryIndex,
                                updateReq,
                                "Master forwarding replicated balance update for player '"
                                        + playReq.getPlayerId() + "' to successor worker ",
                                response -> response instanceof Double
                        );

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
                    boolean replicated = replicateToAllSuccessors(
                            balancePrimaryIndex,
                            updateReq,
                            "Master forwarding replicated balance update for player '"
                                    + playReq.getPlayerId() + "' to successor worker ",
                            response -> response instanceof Double
                    );

                    if (replicated) {
                        System.out.println("Balance replicated successfully for player "
                                + playReq.getPlayerId());
                    } else {
                        System.out.println("WARNING: Balance updated on primary, but replication failed for player "
                                + playReq.getPlayerId());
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

                balanceReq.setIsReplicate(false);
                Object workerResponse = forwardShowBalanceToWorker(balanceReq);

                if (workerResponse instanceof Double) {
                    out.writeObject(workerResponse);
                } else if (workerResponse == null || "PLAYER_BALANCE_NOT_FOUND".equals(workerResponse)) {
                    System.out.println("Primary player worker did not return balance. Trying configured successor replicas...");

                    Object workerResponse2 = sendToFirstValidSuccessor(
                            balanceReq.getPlayerId(),
                            balanceReq,
                            "Master forwarding showBalance for player '" + balanceReq.getPlayerId()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                    );
                    if(workerResponse2 instanceof Double){
                        out.writeObject(workerResponse2);
                    }
                    else{
                        out.writeObject(workerResponse == null ? "FAILED_TO_GET_BALANCE" : workerResponse);
                    }                    
                } else {
                    out.writeObject(workerResponse);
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
                int primaryIndex = getPrimaryWorkerIndex(addReq.getPlayerId());
                Object workerResponse = forwardAddBalanceToWorker(addReq);

                if (workerResponse instanceof Double) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            addReq,
                            "Master forwarding addBalance for player '" + addReq.getPlayerId()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                    );

                    if (replicated) {
                        System.out.println("Player " + addReq.getPlayerId()
                                + " balance replicate updated!");
                    } else {
                        System.out.println("WARNING: Balance was updated on primary, but replication failed for player "
                                + addReq.getPlayerId());
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary player worker unavailable while adding balance for "
                            + addReq.getPlayerId() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            addReq,
                            "Master forwarding addBalance for player '" + addReq.getPlayerId()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                    );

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

                } else if (workerResponse == null || "PLAYER_NOT_FOUND".equals(workerResponse)) {
                    System.out.println("Primary player worker unavailable while getting favorites for "
                            + favoritesReq.getPlayerId() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToFirstValidSuccessor(
                            favoritesReq.getPlayerId(),
                            favoritesReq,
                            "Master forwarding get favorites for player '" + favoritesReq.getPlayerId()
                                    + "' to successor worker ",
                            response -> response instanceof Set<?>
                    );

                    if (replicaResponse instanceof Set<?>) {
                        out.writeObject(replicaResponse);
                    } else {
                        out.writeObject(workerResponse == null
                                ? "FAILED_TO_GET_FAVORITES: primaryResponse=null, replicaResponse=" + replicaResponse
                                : workerResponse);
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
                String favoriteRouteKey = favoriteReq.getPlayerId() == null
                        ? ""
                        : favoriteReq.getPlayerId().trim();
                int primaryIndex = favoriteRouteKey.isEmpty() ? -1 : getPrimaryWorkerIndex(favoriteRouteKey);
                Object workerResponse = forwardFavoriteGameToWorker(favoriteReq);

                if (isFavoriteResponse(workerResponse)) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            favoriteReq,
                            "Master forwarding favorite update for player '" + favoriteRouteKey
                                    + "' to successor worker ",
                            response -> isFavoriteResponse(response)
                    );

                    if (!replicated) {
                        System.out.println("WARNING: Favorite was updated on primary, but replication failed for player "
                                + favoriteReq.getPlayerId());
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary player worker unavailable while updating favorite for "
                            + favoriteReq.getPlayerId() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            favoriteReq,
                            "Master forwarding favorite update for player '" + favoriteRouteKey
                                    + "' to successor worker ",
                            response -> isFavoriteResponse(response)
                    );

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
                int primaryIndex = getPrimaryWorkerIndex(rateReq.getGameName());
                Object workerResponse = forwardRateToWorker(rateReq);

                if (workerResponse instanceof Double) {
                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            rateReq,
                            "Master forwarding rate request for '" + rateReq.getGameName()
                                    + "' to successor worker ",
                            response -> response instanceof Double
                    );

                    if (replicated) {
                        System.out.println("Game " + rateReq.getGameName()
                                + " rate replicate updated!");
                    } else {
                        System.out.println("WARNING: Rating was updated on primary, but replication failed for game "
                                + rateReq.getGameName());
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while rating "
                            + rateReq.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            rateReq,
                            "Master forwarding rate request for '" + rateReq.getGameName()
                                    + "' to successor worker ",
                            response -> response instanceof Double || "ALREADY_RATED".equals(response)
                    );

                    if (replicaResponse instanceof Double) {
                        out.writeObject(replicaResponse);
                    } else if ("ALREADY_RATED".equals(replicaResponse)) {
                        out.writeObject("ALREADY_RATED");
                    } else {
                        out.writeObject("FAILED_TO_RATE_GAME: primaryResponse=null, replicaResponse="
                                + replicaResponse);
                    }

                } else if ("ALREADY_RATED".equals(workerResponse)) {
                    out.writeObject("ALREADY_RATED");

                } else if ("Game not found".equals(workerResponse) || "GAME_NOT_FOUND".equals(workerResponse)) {
                    out.writeObject("GAME_NOT_FOUND");

                } else {
                    out.writeObject("FAILED_TO_RATE_GAME: " + workerResponse);
                }

                out.flush();
                return;
            }

            // -------------------- CASE 10B: GET PLAYER'S OWN RATING --------------------
            if (req instanceof GetPlayerRatingRequest) {
                GetPlayerRatingRequest ratingReq = (GetPlayerRatingRequest) req;

                ratingReq.setIsReplicate(false);
                int primaryIndex = getPrimaryWorkerIndex(ratingReq.getGameName());
                Object workerResponse = forwardGetPlayerRatingToWorker(ratingReq);

                if (workerResponse instanceof Integer) {
                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    // Primary game worker unavailable: try the configured successor replicas.
                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            ratingReq,
                            "Master forwarding get-player-rating request for '"
                                    + ratingReq.getGameName() + "' to successor worker ",
                            response -> response instanceof Integer
                    );

                    out.writeObject(replicaResponse instanceof Integer
                            ? replicaResponse
                            : Integer.valueOf(0));

                } else {
                    // GAME_NOT_FOUND or any other non-numeric answer -> treat as "no previous rating".
                    out.writeObject(Integer.valueOf(0));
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
                int primaryIndex = getPrimaryWorkerIndex(updateReq.getGameName());
                Object workerResponse = forwardRiskToWorker(updateReq);

                if (workerResponse instanceof String
                        && ((String) workerResponse).startsWith("Risk of game '")) {

                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            updateReq,
                            "Master forwarding update risk request for '" + updateReq.getGameName()
                                    + "' to successor worker ",
                            response -> "REPLICATE_GAME_RISK_UPDATED".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Game " + updateReq.getGameName()
                                + " risk replicate updated!");
                    } else {
                        System.out.println("WARNING: Risk was updated on primary, but replication failed for game "
                                + updateReq.getGameName());
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while updating risk for "
                            + updateReq.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            updateReq,
                            "Master forwarding update risk request for '" + updateReq.getGameName()
                                    + "' to successor worker ",
                            response -> "REPLICATE_GAME_RISK_UPDATED".equals(response)
                    );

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
                int primaryIndex = getPrimaryWorkerIndex(betReq.getGameName());
                Object workerResponse = sendNewBetRequestToWorker(betReq);

                if (workerResponse instanceof String
                        && ((String) workerResponse).startsWith("Bet of game '")) {

                    boolean replicated = replicateToAllSuccessors(
                            primaryIndex,
                            betReq,
                            "Master forwarding update bet request for '" + betReq.getGameName()
                                    + "' to successor worker ",
                            response -> "REPLICATE_GAME_BET_UPDATED".equals(response)
                    );

                    if (replicated) {
                        System.out.println("Game " + betReq.getGameName()
                                + " bet replicate updated!");
                    } else {
                        System.out.println("WARNING: Bet limits were updated on primary, but replication failed for game "
                                + betReq.getGameName());
                    }

                    out.writeObject(workerResponse);

                } else if (workerResponse == null) {
                    System.out.println("Primary game worker unavailable while updating bet limits for "
                            + betReq.getGameName() + ". Trying configured successor replicas...");

                    Object replicaResponse = sendToAllSuccessorsReturnFirstValid(
                            primaryIndex,
                            betReq,
                            "Master forwarding update bet request for '" + betReq.getGameName()
                                    + "' to successor worker ",
                            response -> "REPLICATE_GAME_BET_UPDATED".equals(response)
                    );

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
        int balancePrimaryIndex = getPrimaryWorkerIndex(minesReq.getPlayerId());
        Object balanceObj = forwardShowBalanceToWorker(balanceReq);
        boolean balanceReadFromReplica = false;

        if (balanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(balanceObj)) {
            System.out.println("Primary player worker did not return balance. Trying configured successor replicas...");

            balanceObj = sendToFirstValidSuccessor(
                    balancePrimaryIndex,
                    balanceReq,
                    "Master forwarding showBalance for player '" + minesReq.getPlayerId()
                            + "' to successor worker ",
                    response -> response instanceof Double
            );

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
        int playReplicaIndex = -1;
        int gamePrimaryIndex = getPrimaryWorkerIndex(minesReq.getGameName());

        if (minesResponseObj == null) {
            System.out.println("Primary game worker did not execute Mines play. Trying configured successor replicas...");

            WorkerResponse minesReplicaResponse = sendToFirstValidSuccessorWithIndex(
                    minesReq.getGameName(),
                    minesReq,
                    "Master forwarding Mines play request for game '" + minesReq.getGameName()
                            + "' to successor worker ",
                    response -> response instanceof MinesPlayResponse
                            && !"GAME_NOT_FOUND".equals(((MinesPlayResponse) response).getMessage())
            );
            minesResponseObj = minesReplicaResponse == null ? null : minesReplicaResponse.response;
            playReplicaIndex = minesReplicaResponse == null ? -1 : minesReplicaResponse.workerIndex;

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
                System.out.println("Primary game worker returned GAME_NOT_FOUND for Mines. Trying configured successor replicas...");

                WorkerResponse minesReplicaResponse = sendToFirstValidSuccessorWithIndex(
                        minesReq.getGameName(),
                        minesReq,
                        "Master forwarding Mines play request for game '" + minesReq.getGameName()
                                + "' to successor worker ",
                        response -> response instanceof MinesPlayResponse
                                && !"GAME_NOT_FOUND".equals(((MinesPlayResponse) response).getMessage())
                );
                minesResponseObj = minesReplicaResponse == null ? null : minesReplicaResponse.response;
                playReplicaIndex = minesReplicaResponse == null ? -1 : minesReplicaResponse.workerIndex;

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

        ReplicateBetRequest replicateBetReq = new ReplicateBetRequest(
                minesReq.getPlayerId(),
                minesReq.getGameName(),
                minesReq.getAmount(),
                payout
        );

        if (!playExecutedOnReplica) {
            boolean replicated = replicateToAllSuccessors(
                    gamePrimaryIndex,
                    replicateBetReq,
                    "Master forwarding replicated bet for '" + minesReq.getGameName()
                            + "' to successor worker ",
                    response -> "BET_REPLICATED".equals(response)
            );

            if (replicated) {
                System.out.println("Mines bet replicated successfully for game "
                        + minesReq.getGameName());
            } else {
                System.out.println("WARNING: Mines bet was stored on primary, but replication failed for game "
                        + minesReq.getGameName());
            }
        } else {
            System.out.println("Mines bet executed on replica for game "
                    + minesReq.getGameName()
                    + " because the primary game worker was unavailable.");

            if (getSuccessorIndexes(gamePrimaryIndex).size() > 1) {
                boolean replicated = replicateToAllSuccessorsExcept(
                        gamePrimaryIndex,
                        playReplicaIndex,
                        replicateBetReq,
                        "Master forwarding replicated bet for '" + minesReq.getGameName()
                                + "' to successor worker ",
                        response -> "BET_REPLICATED".equals(response)
                );

                if (replicated) {
                    System.out.println("Mines bet from replica play also replicated to other successors for game "
                            + minesReq.getGameName());
                } else {
                    System.out.println("WARNING: Mines bet executed on replica, but no additional successor accepted replication for game "
                            + minesReq.getGameName());
                }
            }
        }

        UpdateBalanceRequest updateReq = new UpdateBalanceRequest(
                minesReq.getPlayerId(),
                minesReq.getAmount(),
                payout
        );

        Object newBalanceObj;

        if (balanceReadFromReplica) {
            newBalanceObj = sendToAllSuccessorsReturnFirstValid(
                    balancePrimaryIndex,
                    updateReq,
                    "Master forwarding replicated balance update for player '"
                            + minesReq.getPlayerId() + "' to successor worker ",
                    response -> response instanceof Double
            );
        } else {
            updateReq.setIsReplicate(false);
            newBalanceObj = forwardUpdateBalanceToWorker(updateReq);

            if (newBalanceObj == null || "PLAYER_BALANCE_NOT_FOUND".equals(newBalanceObj)) {
                System.out.println("Primary player worker did not update Mines balance. Trying configured successor replicas...");

                newBalanceObj = sendToAllSuccessorsReturnFirstValid(
                        balancePrimaryIndex,
                        updateReq,
                        "Master forwarding replicated balance update for player '"
                                + minesReq.getPlayerId() + "' to successor worker ",
                        response -> response instanceof Double
                );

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
            boolean replicated = replicateToAllSuccessors(
                    balancePrimaryIndex,
                    updateReq,
                    "Master forwarding replicated balance update for player '"
                            + minesReq.getPlayerId() + "' to successor worker ",
                    response -> response instanceof Double
            );

            if (replicated) {
                System.out.println("Mines balance replicated successfully for player "
                        + minesReq.getPlayerId());
            } else {
                System.out.println("WARNING: Mines balance updated on primary, but replication failed for player "
                        + minesReq.getPlayerId());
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
        return sendToRoutedWorker(username, request,
                "Master forwarding register request for username '" + username + "' to worker ");
    }

    // Στέλνει login request στον worker που αντιστοιχεί στο username
    private Object forwardLoginToWorker(LoginRequest request) {
        String username = request.getUsername();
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
    private List<Integer> getSuccessorIndexes(int primaryIndex) {
        int numberOfWorkers = MasterServer.getNumberOfWorkers();
        int successorCount = Math.min(
                RuntimeConfig.getWorkerSuccessorCount(),
                Math.max(0, numberOfWorkers - 1)
        );

        List<Integer> successors = new ArrayList<>();
        for (int distance = 1; distance <= successorCount; distance++) {
            int successorIndex = Math.floorMod(primaryIndex + distance, numberOfWorkers);
            if (successorIndex != primaryIndex) {
                successors.add(successorIndex);
            }
        }
        return successors;
    }
    
    // Στέλνει request στον primary worker που αντιστοιχεί στο routeKey
    private Object sendToRoutedWorker(String routeKey, Object request, String logPrefix) {
        return sendToWorkerAtIndex(getPrimaryWorkerIndex(routeKey), request, logPrefix);
    }

    // Στέλνει request στον successor worker του primary που αντιστοιχεί στο routeKey
    private Object sendToFirstValidSuccessor(String routeKey, Object request, String logPrefix,
                                             ResponseValidator validator) {
        int primaryIndex = getPrimaryWorkerIndex(routeKey);
        return sendToFirstValidSuccessor(primaryIndex, request, logPrefix, validator);
    }

    private Object sendToFirstValidSuccessor(int primaryIndex, Object request, String logPrefix,
                                             ResponseValidator validator) {
        WorkerResponse result = sendToFirstValidSuccessorWithIndex(
                primaryIndex,
                request,
                logPrefix,
                validator
        );
        return result == null ? null : result.response;
    }

    private WorkerResponse sendToFirstValidSuccessorWithIndex(String routeKey, Object request, String logPrefix,
                                                              ResponseValidator validator) {
        return sendToFirstValidSuccessorWithIndex(
                getPrimaryWorkerIndex(routeKey),
                request,
                logPrefix,
                validator
        );
    }

    private WorkerResponse sendToFirstValidSuccessorWithIndex(int primaryIndex, Object request, String logPrefix,
                                                              ResponseValidator validator) {
        for (int successorIndex : getSuccessorIndexes(primaryIndex)) {
            Object response = sendToReplicaWorkerAtIndex(successorIndex, primaryIndex, request, logPrefix);
            if (validator.isValid(response)) {
                return new WorkerResponse(successorIndex, response);
            }

            log("Replica fallback for primary worker " + primaryIndex
                    + " via successor worker " + successorIndex
                    + " did not return a valid response: " + response);
        }
        return null;
    }

    private Object sendToAllSuccessorsReturnFirstValid(String routeKey, Object request, String logPrefix,
                                                       ResponseValidator validator) {
        return sendToAllSuccessorsReturnFirstValid(
                getPrimaryWorkerIndex(routeKey),
                request,
                logPrefix,
                validator
        );
    }

    private Object sendToAllSuccessorsReturnFirstValid(int primaryIndex, Object request, String logPrefix,
                                                       ResponseValidator validator) {
        Object firstValidResponse = null;

        for (int successorIndex : getSuccessorIndexes(primaryIndex)) {
            Object response = sendToReplicaWorkerAtIndex(successorIndex, primaryIndex, request, logPrefix);
            if (validator.isValid(response)) {
                if (firstValidResponse == null) {
                    firstValidResponse = response;
                }
            } else {
                log("WARNING: Primary-down replica write for primary worker " + primaryIndex
                        + " to successor worker " + successorIndex
                        + " failed. Response: " + response);
            }
        }

        return firstValidResponse;
    }

    private boolean replicateToAllSuccessors(String routeKey, Object request, String logPrefix,
                                             ResponseValidator validator) {
        return replicateToAllSuccessors(getPrimaryWorkerIndex(routeKey), request, logPrefix, validator);
    }

    private boolean replicateToAllSuccessors(int primaryIndex, Object request, String logPrefix,
                                             ResponseValidator validator) {
        return replicateToSuccessors(primaryIndex, -1, request, logPrefix, validator);
    }

    private boolean replicateToAllSuccessorsExcept(int primaryIndex, int excludedSuccessorIndex,
                                                   Object request, String logPrefix,
                                                   ResponseValidator validator) {
        return replicateToSuccessors(primaryIndex, excludedSuccessorIndex, request, logPrefix, validator);
    }

    private boolean replicateToSuccessors(int primaryIndex, int excludedSuccessorIndex, Object request,
                                          String logPrefix, ResponseValidator validator) {
        boolean atLeastOneSuccess = false;

        for (int successorIndex : getSuccessorIndexes(primaryIndex)) {
            if (successorIndex == excludedSuccessorIndex) {
                continue;
            }

            Object response = sendToReplicaWorkerAtIndex(successorIndex, primaryIndex, request, logPrefix);
            if (validator.isValid(response)) {
                atLeastOneSuccess = true;
            } else {
                log("WARNING: Replication for primary worker " + primaryIndex
                        + " to successor worker " + successorIndex
                        + " failed. Response: " + response);
            }
        }

        return atLeastOneSuccess;
    }

    private Object sendToReplicaWorkerAtIndex(int successorIndex, int primaryIndex, Object request,
                                              String logPrefix) {
        setIsReplicateIfSupported(request, true);
        setReplicaOwnerIndexIfSupported(request, primaryIndex);
        try {
            return sendToWorkerAtIndex(successorIndex, request, logPrefix);
        } finally {
            clearReplicaRoutingIfSupported(request);
        }
    }

    // Στέλνει request σε συγκεκριμένο worker index
    private Object sendToWorkerAtIndex(int idx, Object request, String logPrefix) {
        String host = MasterServer.getWorkerHosts().get(idx);
        int port = MasterServer.getWorkerPorts().get(idx);

        log(logPrefix + idx + " (" + host + ":" + port + ")");
        return new Client(host, port).sendAndReceive(request);
    }

    private Object forwardRecoverToWorker(RecoveryRequest request){
        return recoverWorkerData(request.getWorkerIndex());
    }

    private Object finalizeRecoveredWorkerData(RecoveryRequest request){
        syncRecoveredPrimaryToSuccessors(request.getWorkerIndex(), request);
        request.setMode(RecoveryRequest.Mode.RECOVER_WORKER);
        request.setRecovered(true);
        return request;
    }

    private RecoveryRequest recoverWorkerData(int recoveringWorkerIndex) {
        RecoveryRequest primarySnapshot = fetchReplicaSnapshotForOwner(recoveringWorkerIndex, -1);
        if (primarySnapshot == null) {
            System.out.println("Primary recovery failed for worker " + recoveringWorkerIndex
                    + ": no configured successor returned owner bucket "
                    + recoveringWorkerIndex);
            return null;
        }

        RecoveryRequest recoveredData = new RecoveryRequest(recoveringWorkerIndex);
        recoveredData.setMode(RecoveryRequest.Mode.RECOVER_WORKER);
        recoveredData.setOwnerIndex(recoveringWorkerIndex);
        copyPrimarySnapshot(recoveredData, primarySnapshot);
        recoveredData.setRecovered(true);

        for (int ownerIndex : getReplicaOwnerIndexesForWorker(recoveringWorkerIndex)) {
            RecoveryRequest ownerSnapshot = fetchPrimaryOrReplicaSnapshotForOwner(
                    ownerIndex,
                    recoveringWorkerIndex
            );

            if (ownerSnapshot == null) {
                System.out.println("WARNING: Worker " + recoveringWorkerIndex
                        + " could not rebuild replica bucket for owner " + ownerIndex
                        + ". Starting degraded for that bucket.");
                continue;
            }

            recoveredData.putReplicaBucket(ownerIndex, ownerSnapshot);
            System.out.println("Recovered replica bucket for worker " + recoveringWorkerIndex
                    + " owner " + ownerIndex
                    + " games=" + ownerSnapshot.getGames().size()
                    + " balances=" + ownerSnapshot.getPlayerBalances().size());
        }

        return recoveredData;
    }

    private RecoveryRequest fetchPrimaryOrReplicaSnapshotForOwner(int ownerIndex, int recoveringWorkerIndex) {
        if (ownerIndex != recoveringWorkerIndex) {
            RecoveryRequest primarySnapshot = requestRecoverySnapshotFromWorker(
                    ownerIndex,
                    RecoveryRequest.Mode.GET_PRIMARY_SNAPSHOT,
                    ownerIndex,
                    "Master requesting primary snapshot for owner " + ownerIndex + " from worker "
            );

            if (primarySnapshot != null) {
                return primarySnapshot;
            }
        }

        return fetchReplicaSnapshotForOwner(ownerIndex, recoveringWorkerIndex);
    }

    private RecoveryRequest fetchReplicaSnapshotForOwner(int ownerIndex, int skipWorkerIndex) {
        for (int successorIndex : getSuccessorIndexes(ownerIndex)) {
            if (successorIndex == skipWorkerIndex) {
                continue;
            }

            RecoveryRequest snapshot = requestRecoverySnapshotFromWorker(
                    successorIndex,
                    RecoveryRequest.Mode.GET_REPLICA_OF_OWNER,
                    ownerIndex,
                    "Master requesting replica bucket for owner " + ownerIndex + " from worker "
            );

            if (snapshot != null) {
                return snapshot;
            }
        }

        return null;
    }

    private RecoveryRequest requestRecoverySnapshotFromWorker(int workerIndex, RecoveryRequest.Mode mode,
                                                              int ownerIndex, String logPrefix) {
        RecoveryRequest request = new RecoveryRequest(ownerIndex);
        request.setMode(mode);
        request.setOwnerIndex(ownerIndex);
        request.setRecovered(false);

        Object response = sendToWorkerAtIndex(workerIndex, request, logPrefix);
        if (response instanceof RecoveryRequest && ((RecoveryRequest) response).getRecovered()) {
            return (RecoveryRequest) response;
        }

        System.out.println("Recovery request " + mode + " for owner " + ownerIndex
                + " from worker " + workerIndex
                + " did not return a valid snapshot. Response: " + response);
        return null;
    }

    private void syncRecoveredPrimaryToSuccessors(int ownerIndex, RecoveryRequest primarySnapshot) {
        for (int successorIndex : getSuccessorIndexes(ownerIndex)) {
            RecoveryRequest syncRequest = new RecoveryRequest(ownerIndex);
            syncRequest.setMode(RecoveryRequest.Mode.APPLY_REPLICA_BUCKET);
            syncRequest.setOwnerIndex(ownerIndex);
            copyPrimarySnapshot(syncRequest, primarySnapshot);

            Object response = sendToWorkerAtIndex(
                    successorIndex,
                    syncRequest,
                    "Master syncing recovered primary bucket for owner " + ownerIndex
                            + " to successor worker "
            );

            if (response instanceof RecoveryRequest
                    && ((RecoveryRequest) response).getRecovered()) {
                System.out.println("Recovery re-sync for owner " + ownerIndex
                        + " applied on successor worker " + successorIndex);
            } else {
                System.out.println("WARNING: Recovery re-sync for owner " + ownerIndex
                        + " failed on successor worker " + successorIndex
                        + ". Response: " + response);
            }
        }
    }

    private List<Integer> getReplicaOwnerIndexesForWorker(int workerIndex) {
        int numberOfWorkers = MasterServer.getNumberOfWorkers();
        int ownerCount = Math.min(
                RuntimeConfig.getWorkerSuccessorCount(),
                Math.max(0, numberOfWorkers - 1)
        );

        List<Integer> ownerIndexes = new ArrayList<>();
        for (int distance = 1; distance <= ownerCount; distance++) {
            int ownerIndex = Math.floorMod(workerIndex - distance, numberOfWorkers);
            if (ownerIndex != workerIndex) {
                ownerIndexes.add(ownerIndex);
            }
        }
        return ownerIndexes;
    }

    private void copyPrimarySnapshot(RecoveryRequest target, RecoveryRequest source) {
        target.setGames(new HashMap<>(source.getGames()));
        target.setPlayerBalances(new HashMap<>(source.getPlayerBalances()));
        target.setPlayersById(new HashMap<>(source.getPlayersById()));
        target.setUsernameToPlayerId(new HashMap<>(source.getUsernameToPlayerId()));
    }

    // Στέλνει enable request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardEnableToWorker(EnableGameRequest request) {
        String gameName = request.getGameName();
        return sendToRoutedWorker(gameName, request,
                "Master forwarding enable request for '" + gameName + "' to worker ");
    }

    // Στέλνει νέο game στον σωστό worker ή successor worker για αποθήκευση
    private Object forwardGameToWorker(Game game) {
        String gameName = game.getGameName();
        return sendToRoutedWorker(gameName, game,
                "Master forwarding game '" + gameName + "' to worker ");
    }

    // Στέλνει remove game request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRemoveGameToWorker(RemoveGameRequest request){
        String gameName = request.getGameName();
        return sendToRoutedWorker(gameName, request,
                "Master forwarding remove request for '" + gameName + "' to worker ");
    }

    // Στέλνει showBalance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardShowBalanceToWorker(ShowBalanceRequest request) {
        String playerId = request.getPlayerId();
        return sendToRoutedWorker(playerId, request,
                "Master forwarding showBalance for player '" + playerId + "' to worker ");
    }

    // Στέλνει addBalance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardAddBalanceToWorker(AddBalanceRequest request) {
        String playerId = request.getPlayerId();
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
        return sendToRoutedWorker(routeKey, request,
                "Master forwarding favorite update for player '" + routeKey + "' to worker ");
    }

    private Object forwardGetFavoritesToWorker(GetFavoritesRequest request) {
        String playerId = request.getPlayerId();
        if (playerId == null || playerId.trim().isEmpty()) {
            return "PLAYER_NOT_FOUND";
        }

        String routeKey = playerId.trim();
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
                    + " did not respond correctly. Trying configured successors...");

            boolean acceptedByReplica = false;
            for (int successorIndex : getSuccessorIndexes(workerIndex)) {
                PlayerProfitRequest replicaRequest = new PlayerProfitRequest(originalReq.getPlayerId());
                replicaRequest.setJobId(jobId);

                Object successorResponse = sendToReplicaWorkerAtIndex(
                        successorIndex,
                        workerIndex,
                        replicaRequest,
                        "Master forwarding player profit request for logical worker "
                                + workerIndex + " to successor worker "
                );

                if (Boolean.TRUE.equals(successorResponse)) {
                    acceptedByReplica = true;
                    break;
                }
            }

            if (!acceptedByReplica) {
                System.out.println("Failed to contact primary worker "
                        + workerIndex + " or any configured successor");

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

        int numberOfWorkers = MasterServer.getNumberOfWorkers();
    
        for (int workerIndex = 0; workerIndex < numberOfWorkers; workerIndex++) {
    
            // Κάθε logical worker ξεκινάει πάντα ως primary search
            SearchRequest request = new SearchRequest(
                    originalRequest.getPlayerId(),
                    originalRequest.getProviderName(),
                    originalRequest.getMinStars(),
                    originalRequest.getRiskLevel(),
                    originalRequest.getBetCategory()
            );
            request.setJobId(jobId);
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
                    + " did not respond correctly. Trying configured successors...");

            boolean acceptedByReplica = false;
            for (int successorIndex : getSuccessorIndexes(workerIndex)) {
                SearchRequest replicaRequest = new SearchRequest(
                        originalRequest.getPlayerId(),
                        originalRequest.getProviderName(),
                        originalRequest.getMinStars(),
                        originalRequest.getRiskLevel(),
                        originalRequest.getBetCategory()
                );
                replicaRequest.setJobId(jobId);

                Object successorResponse = sendToReplicaWorkerAtIndex(
                        successorIndex,
                        workerIndex,
                        replicaRequest,
                        "Master forwarding search request for logical worker "
                                + workerIndex + " to successor worker "
                );

                if (Boolean.TRUE.equals(successorResponse)) {
                    acceptedByReplica = true;
                    break;
                }
            }

            if (!acceptedByReplica) {
                System.out.println("Failed to contact primary worker "
                        + workerIndex + " or any configured successor");

                return null;
            }
        }
    
        Object reducerResponse = queryReducer(new SearchReducerRequest(jobId));
    
        if (reducerResponse instanceof List<?>) {
            return reducerResponse;
        }
    
        return null;
    }

    // Στέλνει rate request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRateToWorker(RateRequest request) {
        String gameName = request.getGameName();
        return sendToRoutedWorker(gameName, request,
                "Master forwarding rate request for '" + gameName + "' to worker ");
    }

    private Object forwardGetPlayerRatingToWorker(GetPlayerRatingRequest request) {
        String gameName = request.getGameName();
        return sendToRoutedWorker(gameName, request,
                "Master forwarding get-player-rating request for '" + gameName + "' to worker ");
    }

    // Στέλνει risk update request στον worker ή successor worker του συγκεκριμένου game
    private Object forwardRiskToWorker(UpdateRiskRequest request) {
        String gameName = request.getGameName();
        return sendToRoutedWorker(gameName, request,
                "Master forwarding update risk request for '" + gameName + "' to worker ");
    }

    // Στέλνει request αλλαγής bet limits στον worker του συγκεκριμένου game
    private Object sendNewBetRequestToWorker(ChangeBetRequest req) {
        String gameName = req.getGameName();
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
                    + " did not respond correctly. Trying configured successors...");

            boolean acceptedByReplica = false;
            for (int successorIndex : getSuccessorIndexes(workerIndex)) {
                GameProfitRequest replicaRequest = new GameProfitRequest(originalReq.getProviderName());
                replicaRequest.setJobId(jobId);

                Object successorResponse = sendToReplicaWorkerAtIndex(
                        successorIndex,
                        workerIndex,
                        replicaRequest,
                        "Master forwarding game profit request for logical worker "
                                + workerIndex + " to successor worker "
                );

                if (Boolean.TRUE.equals(successorResponse)) {
                    acceptedByReplica = true;
                    break;
                }
            }

            if (!acceptedByReplica) {
                System.out.println("Failed to contact primary worker "
                        + workerIndex + " or any configured successor");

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
        boolean replicated = replicateToAllSuccessors(
                gameName,
                request,
                "Master forwarding replicated bet for '" + gameName + "' to successor worker ",
                response -> "BET_REPLICATED".equals(response)
        );
        return replicated ? "BET_REPLICATED" : null;
    }
    
    // Στέλνει Update balance request στον worker ή successor worker του συγκεκριμένου player
    private Object forwardUpdateBalanceToWorker(UpdateBalanceRequest request) {
        String playerId = request.getPlayerId();
        return sendToRoutedWorker(playerId, request,
                "Master forwarding balance update for player '" + playerId + "' to worker ");
    }

    // Παράγει globally unique jobId για MapReduce requests.
    // Είναι ασφαλές και όταν τρέχουν πολλοί active Masters ταυτόχρονα.
    private static String getNextJobId() {
        return GenerateJobIDs.generate();
    }

}
