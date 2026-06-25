package com.example.myfrouta.manager.network;

import com.example.myfrouta.manager.util.Constants;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * The ONLY place in the manager app that knows about sockets / ObjectStreams.
 *
 * It speaks the existing backend protocol: write one Serializable request object,
 * read back one Serializable response object. This is the single network layer that
 * a future API/REST client would replace, leaving ManagerService and the UI untouched.
 */
public class SocketClient {

    private final String preferredHost;
    private final int port;

    public SocketClient(String preferredHost, int port) {
        this.preferredHost = preferredHost;
        this.port = port;
    }

    /**
     * Sends a request and returns the Master's response, or null if no host answered.
     * Tries each configured host in order (real device IP, emulator alias, loopback).
     */
    public Object sendAndReceive(Object request) {
        String[] hosts = Constants.getMasterHostCandidates(preferredHost);
        if (hosts == null || hosts.length == 0) {
            return null;
        }

        for (String host : hosts) {
            if (host == null || host.trim().isEmpty()) {
                continue;
            }
            Object response = sendToHost(host.trim(), request);
            if (response != null) {
                return response;
            }
        }
        return null;
    }

    private Object sendToHost(String host, Object request) {
        Socket socket = null;
        ObjectOutputStream out = null;
        ObjectInputStream in = null;

        try {
            // Connect timeout keeps the background thread from hanging on an unreachable host.
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), Constants.MASTER_CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(10000);

            out = new ObjectOutputStream(socket.getOutputStream());
            out.writeObject(request);
            out.flush();

            in = new ObjectInputStream(socket.getInputStream());
            return in.readObject();

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        } finally {
            closeQuietly(in);
            closeQuietly(out);
            closeQuietly(socket);
        }
    }

    private void closeQuietly(java.io.Closeable c) {
        try {
            if (c != null) {
                c.close();
            }
        } catch (Exception ignored) {
        }
    }

    private void closeQuietly(Socket s) {
        try {
            if (s != null) {
                s.close();
            }
        } catch (Exception ignored) {
        }
    }
}
