package frout.PartialResults;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import frout.Game;

public class SearchPartialResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String jobId;
    private final List<Game> games;

    public SearchPartialResult(String jobId, List<Game> games) {
        this.jobId = jobId;
        this.games = new ArrayList<>(games);
    }

    public String getJobId() {
        return jobId;
    }

    public List<Game> getGames() {
        return new ArrayList<>(games);
    }
}