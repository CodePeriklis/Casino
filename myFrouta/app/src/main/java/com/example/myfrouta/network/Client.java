package com.example.myfrouta.network;

import com.example.myfrouta.util.Constants;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

// Low-level TCP client used by the Android app to talk to the Java Master with Serializable objects.
public class Client {

    private final String host;
    private final int port;

    public Client(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public static Object sendAndReceiveAny(String[] hosts, int port, Object obj) {
        // Android may run in different network environments, so try each configured host in order.
        if (hosts == null || hosts.length == 0) {
            return null;
        }

        for (String candidateHost : hosts) {
            if (candidateHost == null || candidateHost.trim().isEmpty()) {
                continue;
            }

            Object response = new Client(candidateHost.trim(), port).sendAndReceive(obj);
            if (response != null) {
                return response;
            }
        }

        return null;
    }

    public Object sendAndReceive(Object obj) {
        Socket socket = null;
        ObjectOutputStream out = null;
        ObjectInputStream in = null;

        try {
            // Use a connect timeout so the UI thread that launched this background call is not stuck forever.
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), Constants.MASTER_CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(10000);

            // Object streams are the app/backend protocol: request object out, response object back.
            out = new ObjectOutputStream(socket.getOutputStream());
            out.writeObject(obj);
            out.flush();

            in = new ObjectInputStream(socket.getInputStream());
            return in.readObject();

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        } finally {
            // Close streams and socket independently so one close failure does not hide the rest.
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Exception ignored) {
            }

            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }

            try {
                if (socket != null) {
                    socket.close();
                }
            } catch (Exception ignored) {
            }
        }
    }
}
