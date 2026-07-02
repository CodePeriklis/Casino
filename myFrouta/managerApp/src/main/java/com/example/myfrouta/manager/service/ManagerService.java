package com.example.myfrouta.manager.service;

import com.example.myfrouta.manager.network.SocketClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import frout.Game;
import frout.GameProfitResult;
import frout.Requests.ChangeBetRequest;
import frout.Requests.EnableGameRequest;
import frout.Requests.GameProfitRequest;
import frout.Requests.ManagerListGameStatusesRequest;
import frout.Requests.PlayerProfitRequest;
import frout.Requests.RemoveGameRequest;
import frout.Requests.SearchRequest;
import frout.Requests.UpdateRiskRequest;

/**
 * Domain layer for the manager panel. The UI calls these methods and never touches sockets.
 *
 * Each method runs synchronously (blocking) on whatever thread calls it, exactly like the
 * existing player-side PlayerService. Activities are responsible for calling these on a
 * background thread (see BaseManagerActivity).
 *
 * Only the {@link SocketClient} dependency is network-aware; swapping it for an HTTP/REST
 * client later is the single change needed to put an API server in front of the Master.
 */
public class ManagerService {

    private final SocketClient client;

    public ManagerService(String masterHost, int masterPort) {
        this.client = new SocketClient(masterHost, masterPort);
    }

    // -------------------- Manage games --------------------

    public List<Game> listActiveGames() {
        Object response = client.sendAndReceive(new SearchRequest("manager", null, null, null, null));
        List<Game> games = new ArrayList<>();

        if (!(response instanceof List<?>)) {
            return games;
        }

        for (Object obj : (List<?>) response) {
            if (obj instanceof Game) {
                games.add((Game) obj);
            }
        }
        return games;
    }

    /**
     * Manager-only status lookup. Sends the local catalog game names and returns a
     * name -> status map where status is ACTIVE / INACTIVE / NOT_ADDED.
     * Does not use the player SearchRequest flow.
     */
    public Map<String, String> getGameStatuses(List<String> gameNames) {
        Map<String, String> statuses = new HashMap<>();
        if (gameNames == null || gameNames.isEmpty()) {
            return statuses;
        }

        Object response = client.sendAndReceive(new ManagerListGameStatusesRequest(gameNames));
        if (response instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) response).entrySet()) {
                if (entry.getKey() instanceof String && entry.getValue() instanceof String) {
                    statuses.put((String) entry.getKey(), (String) entry.getValue());
                }
            }
        }
        return statuses;
    }

    public String removeGame(String gameName) {
        if (isBlank(gameName)) {
            return "Game name cannot be empty.";
        }
        Object response = client.sendAndReceive(new RemoveGameRequest(gameName.trim()));
        return asMessage(response);
    }

    public String enableGame(String gameName) {
        if (isBlank(gameName)) {
            return "Game name cannot be empty.";
        }
        Object response = client.sendAndReceive(new EnableGameRequest(gameName.trim()));
        return asMessage(response);
    }

    public String updateRisk(String gameName, String risk) {
        if (isBlank(gameName)) {
            return "Game name cannot be empty.";
        }
        if (isBlank(risk)) {
            return "Risk cannot be empty.";
        }
        String r = risk.trim().toLowerCase();
        if (!r.equals("low") && !r.equals("medium") && !r.equals("high")) {
            return "Risk must be low / medium / high.";
        }
        Object response = client.sendAndReceive(new UpdateRiskRequest(r, gameName.trim()));
        return asMessage(response);
    }

    public String changeMinBet(String gameName, double minBet) {
        if (isBlank(gameName)) {
            return "Game name cannot be empty.";
        }
        if (minBet < 0.1) {
            return "MinBet must be >= 0.1.";
        }
        // maxBet = 0.0 means "do not touch maxBet" (same convention as the console Manager).
        Object response = client.sendAndReceive(new ChangeBetRequest(gameName.trim(), minBet, 0.0));
        return asMessage(response);
    }

    public String changeMaxBet(String gameName, double maxBet) {
        if (isBlank(gameName)) {
            return "Game name cannot be empty.";
        }
        if (maxBet <= 0) {
            return "MaxBet must be positive.";
        }
        // minBet = 0.0 means "do not touch minBet".
        Object response = client.sendAndReceive(new ChangeBetRequest(gameName.trim(), 0.0, maxBet));
        return asMessage(response);
    }

    // -------------------- Add game --------------------

    public String addGame(Game game) {
        if (game == null) {
            return "Game cannot be null.";
        }
        Object response = client.sendAndReceive(game);
        return asMessage(response);
    }

    // -------------------- Profits --------------------

    /**
     * Total profit for a single player. Returns null if the Master is unreachable or
     * answered with something other than a number.
     */
    public Double getProfitPerPlayer(String playerId) {
        if (isBlank(playerId)) {
            return null;
        }
        Object response = client.sendAndReceive(new PlayerProfitRequest(playerId.trim()));
        if (response instanceof Double) {
            return (Double) response;
        }
        if (response instanceof Number) {
            return ((Number) response).doubleValue();
        }
        return null;
    }

    /**
     * Profit per game for a provider. Returns null if the Master is unreachable or
     * answered with something other than a GameProfitResult.
     */
    public GameProfitResult getProfitPerProvider(String providerName) {
        if (isBlank(providerName)) {
            return null;
        }
        Object response = client.sendAndReceive(new GameProfitRequest(providerName.trim()));
        if (response instanceof GameProfitResult) {
            return (GameProfitResult) response;
        }
        return null;
    }

    // -------------------- helpers --------------------

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String asMessage(Object response) {
        if (response == null) {
            return "No response from Master. Check that the Master is running and the host is correct.";
        }
        return response.toString();
    }
}