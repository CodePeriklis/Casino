package com.example.myfrouta;

import java.util.Locale;

import frout.Game;

// Centralizes the special display/routing rules for the fruit-themed slot game.
public final class FruitSlotTheme {

    // A fixed high index keeps this theme distinct from the generic detail-page themes.
    public static final int THEME_INDEX = 88;
    public static final String DISPLAY_GAME_NAME = "Fruit Slot";

    private FruitSlotTheme() {
    }

    public static boolean isFruitSlotGame(Game game) {
        // Match either the visible backend game name or the hash key used by older JSON files.
        return game != null
                && (isFruitSlotGameName(game.getGameName()) || isFruitSlotGameName(game.getHashKey()));
    }


    public static int themeIndexFor(Game game, int fallback) {
        // Fruit slot uses its own theme marker; every other game keeps the caller's fallback.
        return isFruitSlotGame(game) ? THEME_INDEX : fallback;
    }

    public static boolean isFruitSlotGameName(String value) {
        // Normalize manager-entered names so "fruit-slot", "fruit slot", and "FruitSlot" match.
        if (value == null) {
            return false;
        }

        String normalized = value.trim()
                .replace(" ", "")
                .replace("_", "")
                .replace("-", "")
                .toLowerCase(Locale.US);

        return "game1".equals(normalized)
                || "fruit".equals(normalized)
                || "fruitslot".equals(normalized)
                || "froutaslot".equals(normalized)
                || "froutafruit".equals(normalized);
    }
}
