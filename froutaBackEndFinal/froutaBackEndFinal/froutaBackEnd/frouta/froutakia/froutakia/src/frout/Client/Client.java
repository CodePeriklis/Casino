package frout.Client;

import java.io.*;
import java.net.*;

import frout.Config.RuntimeConfig;

public class Client {

    private String host;
    private int port;

    public Client(String host, int port) {
        this.host = host;
        this.port = port;
    }

    // Στέλνει object χωρίς να περιμένει response
    public void sendObject(Object obj) {
        sendObject(obj, true);
    }

    // Προσπαθεί να στείλει object και επιστρέφει αν πέτυχε
    public boolean trySendObject(Object obj) {
        return execute(obj, false, false) != null;
    }

    // Εκτελεί το socket communication με ή χωρίς response
    private Object execute(Object obj, boolean expectResponse, boolean logSent) {
        Socket socket = null;
        ObjectOutputStream out = null;
        ObjectInputStream in = null;

        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), RuntimeConfig.getSocketConnectTimeoutMs());
            socket.setSoTimeout(RuntimeConfig.getSocketReadTimeoutMs());

            out = new ObjectOutputStream(socket.getOutputStream());

            out.writeObject(obj);
            out.flush();

            if (logSent) {
                System.out.println("Object sent to server");
            }

            if (!expectResponse) {
                return Boolean.TRUE;
            }

            in = new ObjectInputStream(socket.getInputStream());
            return in.readObject();

        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Could not contact " + host + ":" + port
                    + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
            return null;

        } finally {
            try {
                if (in != null) in.close();
                if (out != null) out.close();
                if (socket != null) socket.close();
            } catch (IOException e) {
                System.out.println("Could not close connection to " + host + ":" + port
                        + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
            }
        }
    }

    // Στέλνει object χωρίς να περιμένει response και επιστρέφει αν στάλθηκε
    private boolean sendObject(Object obj, boolean logSent) {
        return execute(obj, false, logSent) != null;
    }

    // Στέλνει object και περιμένει response από τον server
    public Object sendAndReceive(Object obj) {
        return execute(obj, true, false);
    }
}
