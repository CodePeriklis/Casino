package frout.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public final class RuntimeConfig {

    private static final String DEFAULT_CONFIG_PATH = "config/runtime-local.properties";
    private static final Properties PROPS = loadProperties();

    private RuntimeConfig() {
        // Utility class
    }

    private static Properties loadProperties() {
        String configPath = System.getProperty("frout.runtime.config");

        if (configPath == null || configPath.trim().isEmpty()) {
            configPath = System.getenv("FROUT_RUNTIME_CONFIG");
        }

        if (configPath == null || configPath.trim().isEmpty()) {
            configPath = DEFAULT_CONFIG_PATH;
        }

        Properties props = new Properties();
        File file = new File(configPath);

        if (!file.isFile()) {
            System.out.println("Runtime config file not found: " + file.getAbsolutePath());
            System.out.println("Using system properties / environment variables / default values.");
            return props;
        }

        try (FileInputStream fis = new FileInputStream(file)) {
            props.load(fis);
            System.out.println("Loaded runtime config: " + file.getAbsolutePath());
            return props;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load runtime config: " + file.getAbsolutePath(), e);
        }
    }

    private static String getString(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);

        if (value == null || value.trim().isEmpty()) {
            value = System.getenv(envName);
        }

        if (value == null || value.trim().isEmpty()) {
            value = PROPS.getProperty(propertyName);
        }

        if (value == null || value.trim().isEmpty()) {
            return defaultValue;
        }

        return value.trim();
    }

    private static int getInt(String propertyName, String envName, int defaultValue) {
        String value = getString(propertyName, envName, String.valueOf(defaultValue));

        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Invalid integer config for " + propertyName + "/" + envName + ": " + value, e
            );
        }
    }

    // ---------------- SOCKET TIMEOUTS ----------------

    public static int getSocketConnectTimeoutMs() {
        return getInt("frout.socket.connectTimeoutMs", "FROUT_SOCKET_CONNECT_TIMEOUT_MS", 1500);
    }

    public static int getSocketReadTimeoutMs() {
        return getInt("frout.socket.readTimeoutMs", "FROUT_SOCKET_READ_TIMEOUT_MS", 60000);
    }

    public static int getInboundRequestTimeoutMs() {
        return getInt("frout.socket.inboundRequestTimeoutMs", "FROUT_SOCKET_INBOUND_REQUEST_TIMEOUT_MS", 5000);
    }


    // ---------------- WORKERS ----------------

    public static String getWorkersConfigPath() {
        return getString("frout.workers.config", "FROUT_WORKERS_CONFIG", "config.txt");
    }

    public static int getWorkerSuccessorCount() {
        return getInt("frout.worker.successorCount", "FROUT_WORKER_SUCCESSOR_COUNT", 1);
    }

    public static void validateWorkerSuccessorCount(int workerCount) {
        int successorCount = getWorkerSuccessorCount();
        int maxSuccessorCount = workerCount - 1;

        if (successorCount < 1 || successorCount > maxSuccessorCount) {
            throw new IllegalArgumentException(
                    "Invalid frout.worker.successorCount=" + successorCount
                            + ". It must be >= 1 and <= workerCount - 1 ("
                            + maxSuccessorCount + ") for workerCount=" + workerCount + "."
            );
        }
    }

    // ---------------- MASTER SERVER ----------------

    public static String getMasterBindHost() {
        return getString("frout.master.bindHost", "FROUT_MASTER_BIND_HOST", "0.0.0.0");
    }

    public static int getMasterPort() {
        return getInt("frout.master.port", "FROUT_MASTER_PORT", 4321);
    }

    public static int getMasterBacklog() {
        return getInt("frout.master.backlog", "FROUT_MASTER_BACKLOG", 500);
    }

    // Για πολλούς Masters στο ίδιο PC:
    // masterId = "0", "1", "2" κλπ.
    public static String getMasterBindHost(String masterId) {
        return getString(
                "frout.master." + masterId + ".bindHost",
                "FROUT_MASTER_" + masterId.toUpperCase() + "_BIND_HOST",
                getMasterBindHost()
        );
    }

    public static int getMasterPort(String masterId) {
        return getInt(
                "frout.master." + masterId + ".port",
                "FROUT_MASTER_" + masterId.toUpperCase() + "_PORT",
                getMasterPort()
        );
    }

    public static int getMasterBacklog(String masterId) {
        return getInt(
                "frout.master." + masterId + ".backlog",
                "FROUT_MASTER_" + masterId.toUpperCase() + "_BACKLOG",
                getMasterBacklog()
        );
    }

    // Αυτό είναι το endpoint που χρησιμοποιούν workers/clients για να βρουν master.
    // Με HAProxy/Keepalived θα δείχνει στο Virtual IP ή στο HAProxy endpoint.
    public static String getMasterEntryHost() {
        return getString("frout.master.entry.host", "FROUT_MASTER_ENTRY_HOST", "localhost");
    }

    public static int getMasterEntryPort() {
        return getInt("frout.master.entry.port", "FROUT_MASTER_ENTRY_PORT", 4321);
    }

    // ---------------- REDUCER ----------------

    public static String getReducerBindHost() {
        return getString("frout.reducer.bindHost", "FROUT_REDUCER_BIND_HOST", "0.0.0.0");
    }

    public static String getReducerHost() {
        return getString("frout.reducer.host", "FROUT_REDUCER_HOST", "localhost");
    }

    public static int getReducerPort() {
        return getInt("frout.reducer.port", "FROUT_REDUCER_PORT", 7000);
    }

    public static int getReducerBacklog() {
        return getInt("frout.reducer.backlog", "FROUT_REDUCER_BACKLOG", 500);
    }

    // ---------------- SECURE RANDOM GENERATOR ----------------

    public static String getSrgBindHost() {
        return getString("frout.srg.bindHost", "FROUT_SRG_BIND_HOST", "0.0.0.0");
    }

    public static String getSrgHost() {
        return getString("frout.srg.host", "FROUT_SRG_HOST", "localhost");
    }

    public static int getSrgPort() {
        return getInt("frout.srg.port", "FROUT_SRG_PORT", 8000);
    }

    public static int getSrgBacklog() {
        return getInt("frout.srg.backlog", "FROUT_SRG_BACKLOG", 200);
    }
}
