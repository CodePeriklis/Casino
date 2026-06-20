package com.example.myfrouta.util;


// Central place for app-wide network defaults and fallback identifiers.
public final class Constants {

    // Utility class: prevent accidental instances.
    private Constants() {
    }

    /*
     * Βάλε εδώ την IP του υπολογιστή που τρέχει τον Master.
     *
     * Αν τρέχεις Android Emulator και ο Master τρέχει στο ίδιο PC:
     * MASTER_HOST = "10.0.2.2"
     *
     * Αν τρέχεις σε πραγματικό κινητό:
     * MASTER_HOST = "192.168.x.x"
     * Το δικό μου IP για να συνδέω το κινητό: 192.168.1.2
     */
    public static final String MASTER_HOST = "192.168.1.2";
    public static final String[] MASTER_HOST_CANDIDATES = {
            MASTER_HOST,     // The host selected for this run should be tried first.
            "10.0.2.2",      // Android emulator -> host machine.
            "127.0.0.1"      // Real device over USB when `adb reverse tcp:4321 tcp:4321` is active.
    };
    public static final int MASTER_PORT = 4321;
    public static final int MASTER_CONNECT_TIMEOUT_MS = 1500;

    public static String[] getMasterHostCandidates(String preferredHost) {
        // If no explicit host is selected, use the standard candidate order.
        if (preferredHost == null || preferredHost.trim().isEmpty()) {
            return MASTER_HOST_CANDIDATES;
        }

        // Put the selected host first so every socket request does not wait on wrong fallbacks.
        String preferred = preferredHost.trim();
        if (MASTER_HOST.equals(preferred)) {
            return MASTER_HOST_CANDIDATES;
        }
        if ("10.0.2.2".equals(preferred)) {
            return new String[] {
                    "10.0.2.2",
                    MASTER_HOST,
                    "127.0.0.1"
            };
        }
        if ("127.0.0.1".equals(preferred)) {
            return new String[] {
                    "127.0.0.1",
                    MASTER_HOST,
                    "10.0.2.2"
            };
        }
        return new String[] {
                preferred,
                MASTER_HOST,
                "10.0.2.2",
                "127.0.0.1"
        };
    }

    /*
     * Dummy player για την πρώτη έκδοση του Android app.
     * Αργότερα μπορείς να το αντικαταστήσεις με login/registration.
     */
    public static final String DEFAULT_PLAYER_ID = "p1";
}
