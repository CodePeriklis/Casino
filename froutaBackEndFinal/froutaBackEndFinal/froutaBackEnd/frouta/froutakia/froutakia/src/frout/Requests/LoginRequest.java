package frout.Requests;

import java.io.Serializable;

public class LoginRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String username;
    private final String password;

    public LoginRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }


    public boolean isReplicate = false;
    private int replicaOwnerIndex = -1;
    public boolean getIsReplicate(){
        return isReplicate;
    }
    
    public void setIsReplicate(boolean isReplicate){
        this.isReplicate = isReplicate;
    }

    public int getReplicaOwnerIndex() {
        return replicaOwnerIndex;
    }

    public void setReplicaOwnerIndex(int replicaOwnerIndex) {
        this.replicaOwnerIndex = replicaOwnerIndex;
    }
    
    @Override
    public String toString() {
        return "LoginRequest{" +
                "username='" + username + '\'' +
                '}';
    }
}