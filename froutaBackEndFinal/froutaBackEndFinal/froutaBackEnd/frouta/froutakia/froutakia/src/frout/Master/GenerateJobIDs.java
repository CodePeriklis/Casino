package frout.Master;

import java.util.UUID;

public final class GenerateJobIDs {

    private GenerateJobIDs() {
        // Utility class. Δεν θέλουμε να δημιουργούνται αντικείμενα από αυτή την κλάση.
    }

    public static String generate() {
        return UUID.randomUUID().toString();
    }
}