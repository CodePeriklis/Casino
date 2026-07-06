package com.example.myfrouta.network;

import com.example.myfrouta.util.Constants;

import frout.Game;
import frout.Requests.AddBalanceRequest;
import frout.Requests.FavoriteGameRequest;
import frout.Requests.GetFavoritesRequest;
import frout.Requests.PlayRequest;
import frout.Requests.GetPlayerRatingRequest;
import frout.Requests.RateRequest;
import frout.Requests.SearchRequest;
import frout.Requests.ShowBalanceRequest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Service layer for player actions: search games, add balance, rate, play, and read balance.
public class PlayerService {

    private final String playerId;
    private final String masterHost;
    private final int masterPort;

    // Cached search results let UI code refer to a game by list index after filtering.
    private final List<Game> lastSearchResults = new ArrayList<>();

    public PlayerService(String playerId, String masterHost, int masterPort) {
        this.playerId = playerId;
        this.masterHost = masterHost;
        this.masterPort = masterPort;
    }

    private Object sendRequestToMaster(Object request) {
        // All player operations use the same TCP/Serializable path through the Master.
        return Client.sendAndReceiveAny(
                Constants.getMasterHostCandidates(masterHost),
                masterPort,
                request
        );
    }

    public List<Game> search(String providerName,
                             Double minStars,
                             String riskLevel,
                             String betCategory) {

        // Null filter fields mean "do not filter by this criterion" on the backend.
        SearchRequest request = new SearchRequest(
                playerId,
                emptyToNull(providerName),
                minStars,
                emptyToNull(riskLevel),
                emptyToNull(betCategory)
        );

        Object response = sendRequestToMaster(request);

        synchronized (lastSearchResults) {
            // Replace the cache atomically so later play/rate calls use the same list the user sees.
            lastSearchResults.clear();

            if (!(response instanceof List<?>)) {
                return new ArrayList<>();
            }

            List<?> rawList = (List<?>) response;
            for (Object obj : rawList) {
                if (obj instanceof Game) {
                    lastSearchResults.add((Game) obj);
                }
            }

            return new ArrayList<>(lastSearchResults);
        }
    }

    public Object addBalance(double tokens) {
        // Validate locally before spending a socket round-trip.
        if (tokens <= 0) {
            return "Tokens must be positive.";
        }

        AddBalanceRequest request = new AddBalanceRequest(playerId, tokens);
        return sendRequestToMaster(request);
    }

    public Object setFavorite(String gameName, boolean favorite) {
        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        FavoriteGameRequest request = new FavoriteGameRequest(playerId, gameName.trim(), favorite);
        return sendRequestToMaster(request);
    }

    public Set<String> getFavoriteGameNames() {
        Object response = sendRequestToMaster(new GetFavoritesRequest(playerId));
        Set<String> favorites = new HashSet<>();

        if (!(response instanceof Set<?>)) {
            return favorites;
        }

        Set<?> rawFavorites = (Set<?>) response;
        for (Object obj : rawFavorites) {
            if (obj instanceof String) {
                String gameName = ((String) obj).trim();
                if (!gameName.isEmpty()) {
                    favorites.add(gameName);
                }
            }
        }

        return favorites;
    }



    public Object rateGameByName(String gameName, int rating) {
        // This overload is safer when the Activity already has the backend game name.
        if (rating < 1 || rating > 5) {
            return "Rating must be between 1 and 5.";
        }

        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        RateRequest request = new RateRequest(playerId, gameName.trim(), rating);
        return sendRequestToMaster(request);
    }

    /**
     * Returns the player's own previous rating for a game (1..5), or 0 if they have not
     * rated it yet or the server is unreachable. Used to pre-fill the review dialog stars.
     */
    public int getPlayerRating(String gameName) {
        if (gameName == null || gameName.trim().isEmpty()) {
            return 0;
        }

        Object response = sendRequestToMaster(
                new GetPlayerRatingRequest(playerId, gameName.trim()));

        if (response instanceof Integer) {
            return (Integer) response;
        }
        if (response instanceof Number) {
            return ((Number) response).intValue();
        }
        return 0;
    }



    public Object playByGameName(String gameName, double amount) {
        // Most current game screens call this direct-name path to avoid stale list indexes.
        if (amount <= 0) {
            return "Bet must be positive.";
        }

        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        PlayRequest request = new PlayRequest(playerId, gameName.trim(), amount);
        return sendRequestToMaster(request);
        }

    public Object playPlinkoByGameName(String gameName, double amount) {
        // Plinko intentionally uses the same backend PlayRequest path as the normal one-shot games.
        return playByGameName(gameName, amount);
    }

    public Object playMinesByGameName(String gameName, double amount, int boxesToOpen) {
        // Mines still uses PlayRequest, but boxesToOpen tells the backend how many tiles to reveal.
        if (amount <= 0) {
            return "Bet must be positive.";
        }

        if (boxesToOpen < 1 || boxesToOpen > 10) {
            return "Boxes must be between 1 and 10.";
        }

        if (gameName == null || gameName.trim().isEmpty()) {
            return "Invalid game name.";
        }

        PlayRequest request = new PlayRequest(playerId, gameName.trim(), amount, boxesToOpen);
        return sendRequestToMaster(request);
    }

    public Double getCurrentBalance() {
        // Balance reads return null when the server is unreachable or responds with an error string.
        Object response = sendRequestToMaster(new ShowBalanceRequest(playerId));
        if (response instanceof Double) {
            return (Double) response;
        }
        return null;
    }



    private String emptyToNull(String value) {
        // Backend filters use null, not empty strings, to mean "ignore this filter".
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
