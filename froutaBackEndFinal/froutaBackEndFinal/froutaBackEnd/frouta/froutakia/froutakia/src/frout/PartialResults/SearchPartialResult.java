package frout.PartialResults;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import frout.Game;

public class SearchPartialResult implements Serializable {
    private final int jobId;
    private final List<Game> games;

    public SearchPartialResult(int jobId, List<Game> games) {
        this.jobId = jobId;
        this.games = new ArrayList<>(games);
    }

    public int getJobId() {
        return jobId;
    }

    public List<Game> getGames() {
        return new ArrayList<>(games);
    }
}