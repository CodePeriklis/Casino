package frout;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import frout.Config.RuntimeConfig;

/**
 * Ξ”ΞΉΞ±Ξ²Ξ¬Ξ¶ΞµΞΉ worker endpoints Ξ±Ο€Ο config Ξ±ΟΟ‡ΞµΞ―ΞΏ.
 */
public final class WorkerConfig {

    public static final String DEFAULT_CONFIG_PATH =
        System.getProperty("frout.config", RuntimeConfig.getWorkersConfigPath());
        
    private final List<String> hosts;
    private final List<Integer> ports;

    private WorkerConfig(List<String> hosts, List<Integer> ports) {
        this.hosts = new ArrayList<>(hosts);
        this.ports = new ArrayList<>(ports);
    }

    /**
     * Ξ¦ΞΏΟΟ„ΟΞ½ΞµΞΉ worker configuration Ξ±Ο€Ο Ξ±ΟΟ‡ΞµΞ―ΞΏ.
     *
     * strict = true:
     * - invalid Ξ³ΟΞ±ΞΌΞΌΞ® -> IOException
     * - ΞΊΞµΞ½Ο config -> IOException
     *
     * strict = false:
     * - invalid Ξ³ΟΞ±ΞΌΞΌΞ­Ο‚ Ξ±Ξ³Ξ½ΞΏΞΏΟΞ½Ο„Ξ±ΞΉ
     */
    public static WorkerConfig loadConfig(String filename, boolean strict) throws IOException {
        List<String> hosts = new ArrayList<>();
        List<Integer> ports = new ArrayList<>();

        File configFile = resolveConfigFile(filename);

        try (BufferedReader br = new BufferedReader(new FileReader(configFile))) {
            String line;

            while ((line = br.readLine()) != null) {
                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                String[] parts = line.split("\\s+");
                if (parts.length != 2) {
                    if (strict) {
                        throw new IOException("Invalid config line: " + line);
                    } else {
                        continue;
                    }
                }

                String host = parts[0];
                int port;

                try {
                    port = Integer.parseInt(parts[1]);
                } catch (NumberFormatException e) {
                    if (strict) {
                        throw new IOException("Invalid port in config line: " + line, e);
                    } else {
                        continue;
                    }
                }

                hosts.add(host);
                ports.add(port);
            }
        }

        if (strict && ports.isEmpty()) {
            throw new IOException("No workers defined in config.");
        }

        RuntimeConfig.validateWorkerSuccessorCount(ports.size());

        return new WorkerConfig(hosts, ports);
    }

    private static File resolveConfigFile(String filename) throws IOException {
        File requestedFile = new File(filename);

        if (requestedFile.isFile()) {
            return requestedFile;
        }

        if (requestedFile.isAbsolute()) {
            throw new FileNotFoundException("Config file not found: " + requestedFile.getAbsolutePath());
        }

        File classpathConfig = findConfigNearClasspath(filename);
        if (classpathConfig != null) {
            return classpathConfig;
        }

        throw new FileNotFoundException("Config file not found: " + filename
                + " (working directory: " + new File(".").getAbsolutePath() + ")");
    }

    private static File findConfigNearClasspath(String filename) {
        try {
            File current = new File(WorkerConfig.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI());

            if (current.isFile()) {
                current = current.getParentFile();
            }

            while (current != null) {
                File candidate = new File(current, filename);
                if (candidate.isFile()) {
                    return candidate;
                }
                current = current.getParentFile();
            }
        } catch (Exception ignored) {
            // Fall back to the clear FileNotFoundException from resolveConfigFile.
        }

        return null;
    }
    public List<String> getHosts() {
        return new ArrayList<>(hosts);
    }

    public List<Integer> getPorts() {
        return new ArrayList<>(ports);
    }

    public int getWorkerCount() {
        return ports.size();
    }

    public String getHostAt(int index) {
        return hosts.get(index);
    }

    public int getPortAt(int index) {
        return ports.get(index);
    }

    public boolean containsEndpoint(String host, int port) {
        for (int i = 0; i < ports.size(); i++) {
            if (hosts.get(i).equals(host) && ports.get(i) == port) {
                return true;
            }
        }
        return false;
    }

    public int indexOfEndpoint(String host, int port) {
        for (int i = 0; i < ports.size(); i++) {
            if (hosts.get(i).equals(host) && ports.get(i) == port) {
                return i;
            }
        }
        return -1;
    }
}
