package com.example.myfrouta.util;

// Central place for app-wide network defaults and fallback identifiers.
public final class Constants {

    private Constants() {
    }

    public static final int MASTER_PORT = 4321;
    public static final int MASTER_CONNECT_TIMEOUT_MS = 1500;

    // Real phone over USB: run `adb reverse tcp:4321 tcp:4321`, then the app reaches
    // the laptop Master through the phone's localhost.
    public static final String USB_REVERSE_HOST = "127.0.0.1";

    // Android emulator reaches the host machine through this special alias.
    public static final String EMULATOR_HOST = "10.0.2.2";

    // Laptop LAN fallback for real devices on the same Wi-Fi.
    public static final String LAPTOP_LAN_HOST = "192.168.1.237";

    public static final String MASTER_HOST = USB_REVERSE_HOST;

    public static final String[] MASTER_HOST_CANDIDATES = {
            USB_REVERSE_HOST,
            LAPTOP_LAN_HOST,
            EMULATOR_HOST
    };

    public static String[] getMasterHostCandidates(String preferredHost) {
        if (preferredHost == null || preferredHost.trim().isEmpty()) {
            return MASTER_HOST_CANDIDATES;
        }

        String preferred = preferredHost.trim();
        if (USB_REVERSE_HOST.equals(preferred)) {
            return MASTER_HOST_CANDIDATES;
        }
        if (LAPTOP_LAN_HOST.equals(preferred)) {
            return new String[] {LAPTOP_LAN_HOST, USB_REVERSE_HOST, EMULATOR_HOST};
        }
        if (EMULATOR_HOST.equals(preferred)) {
            return new String[] {EMULATOR_HOST, USB_REVERSE_HOST, LAPTOP_LAN_HOST};
        }
        return new String[] {preferred, USB_REVERSE_HOST, LAPTOP_LAN_HOST, EMULATOR_HOST};
    }

    public static final String DEFAULT_PLAYER_ID = "p1";
}
