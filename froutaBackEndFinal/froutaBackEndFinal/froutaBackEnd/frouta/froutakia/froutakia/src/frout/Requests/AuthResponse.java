package frout.Requests;

import java.io.Serializable;

public class AuthResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private final boolean success;
    private final String message;
    private final String playerId;
    private final String username;

    public AuthResponse(boolean success, String message, String playerId, String username) {
        this.success = success;
        this.message = message;
        this.playerId = playerId;
        this.username = username;
    }


    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getUsername() {
        return username;
    }

    @Override
    public String toString() {
        return "AuthResponse{" +
                "success=" + success +
                ", message='" + message + '\'' +
                ", playerId='" + playerId + '\'' +
                ", username='" + username + '\'' +
                '}';
    }
}