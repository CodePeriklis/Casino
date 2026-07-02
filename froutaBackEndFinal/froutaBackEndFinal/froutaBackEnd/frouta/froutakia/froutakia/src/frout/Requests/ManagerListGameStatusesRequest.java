package frout.Requests;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Manager-only request. The manager app sends the game names from its local catalog
 * and the backend answers with a status for each: ACTIVE / INACTIVE / NOT_ADDED.
 *
 * This is completely separate from the player SearchRequest flow.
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
