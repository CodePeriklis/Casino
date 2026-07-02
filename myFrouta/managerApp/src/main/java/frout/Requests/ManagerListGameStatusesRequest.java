package frout.Requests;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Android-side copy of the backend frout.Requests.ManagerListGameStatusesRequest.
 * Same package / fields / serialVersionUID so ObjectOutputStream serialization works.
 *
 * The manager app sends the local catalog game names; the backend answers with a
 * status per game: ACTIVE / INACTIVE / NOT_ADDED.
 */
public class ManagerListGameStatusesRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final List<String> gameNames;

    public ManagerListGameStatusesRequest(List<String> gameNames) {
        this.gameNames = new ArrayList<>(gameNames);
    }

    public List<String> getGameNames() {
        return gameNames;
    }
}
