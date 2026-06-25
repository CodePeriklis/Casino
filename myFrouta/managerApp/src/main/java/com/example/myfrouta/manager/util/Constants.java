package com.example.myfrouta.manager.util;

// Network defaults for the manager panel. Mirrors the player app so both talk to the same Master.
public final class Constants {

    private Constants() {
    }

    /*
     * Βάλε εδώ την IP του υπολογιστή που τρέχει τον Master.
     *
     * Android Emulator + Master στο ίδιο PC : "10.0.2.2"
     * Πραγματικό κινητό                      : "192.168.x.x"
     */
    public static final String MASTER_HOST = "192.168.1.2";
    public static final String[] MASTER_HOST_CANDIDATES = {
            MASTER_HOST,     // The host selected for this run should be tried first.
            "10.0.2.2",      // Android emulator -> host machine.
            "127.0.0.1"      // Real device over USB with `adb reverse tcp:4321 tcp:4321`.
    };
    public static final int MASTER_PORT = 4321;
    public static final int MASTER_CONNECT_TIMEOUT_MS = 1500;

    public static String[] getMasterHostCandidates(String preferredHost) {
        if (preferredHost == null || preferredHost.trim().isEmpty()) {
            return MASTER_HOST_CANDIDATES;
        }

        String preferred = preferredHost.trim();
        if (MASTER_HOST.equals(preferred)) {
            return MASTER_HOST_CANDIDATES;
        }
        if ("10.0.2.2".equals(preferred)) {
            return new String[] {"10.0.2.2", MASTER_HOST, "127.0.0.1"};
        }
        if ("127.0.0.1".equals(preferred)) {
            return new String[] {"127.0.0.1", MASTER_HOST, "10.0.2.2"};
        }
        return new String[] {preferred, MASTER_HOST, "10.0.2.2", "127.0.0.1"};
    }
}
