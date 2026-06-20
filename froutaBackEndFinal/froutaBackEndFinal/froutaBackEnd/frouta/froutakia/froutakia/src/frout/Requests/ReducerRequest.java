package frout.Requests;

import java.io.Serializable;

public class ReducerRequest implements Serializable {

    private static final long serialVersionUID = 1L;
    
    //ΑΥΤΗ Η ΚΛΑΣΗ ΧΡΗΣΙΜΟΠΟΙΕΙΤΑΙ ΑΠΟ ΤΟΝ MASTER ΓΙΑ ΝΑ ΖΗΤΗΣΕΙ ΑΠΟ ΤΟΝ REDUCER TO ΑΠΟΤΕΛΕΣΜΑ ΕΝΟΣ JOBID
    private final int jobId; //monadiko id gia auto to request

    public ReducerRequest(int jobId) {
        this.jobId = jobId;
    }

    public int getJobId() {
        return jobId;
    }


}