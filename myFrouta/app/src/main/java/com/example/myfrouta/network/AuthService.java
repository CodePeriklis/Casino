package com.example.myfrouta.network;

import com.example.myfrouta.util.Constants;

import frout.Requests.AuthResponse;
import frout.Requests.LoginRequest;
import frout.Requests.RegisterRequest;

// Small service layer for authentication requests sent to the Java Master over TCP.
public class AuthService {

    private Object sendRequestToMaster(Object request) {
        // Try all known host candidates so the same APK works on emulator, USB, and LAN.
        return Client.sendAndReceiveAny(
                Constants.MASTER_HOST_CANDIDATES,
                Constants.MASTER_PORT,
                request
        );
    }

    public AuthResponse login(String username, String password) {
        // The backend protocol expects a Serializable LoginRequest and returns AuthResponse on success/failure.
        LoginRequest request = new LoginRequest(username, password);
        Object response = sendRequestToMaster(request);

        if (response instanceof AuthResponse) {
            return (AuthResponse) response;
        }

        // Keep the UI simple: convert network/protocol failures into a normal failed AuthResponse.
        return new AuthResponse(false, "Could not connect to server", null, username);
    }

    public AuthResponse register(String username, String email, String password, String phoneNumber, String homeAddress, String dateOfBirth) {

        // RegisterRequest mirrors the backend player's required account fields.
        RegisterRequest request = new RegisterRequest(
                username,
                email,
                password,
                phoneNumber,
                homeAddress,
                dateOfBirth
        );

        Object response = sendRequestToMaster(request);

        if (response instanceof AuthResponse) {
            return (AuthResponse) response;
        }

        // Returning an AuthResponse avoids null checks spreading through the Activity code.
        return new AuthResponse(false, "Could not connect to server", null, username);
    }
}
