package frout.Requests;

import java.io.Serializable;

public class RandomGenRequest implements Serializable{

    private String hashKey;

    private static final long serialVersionUID = 1L;
    
    public RandomGenRequest(String hashKey){
        this.hashKey=hashKey;
    }

    public String getHashKey(){
        return this.hashKey;
    }
}
