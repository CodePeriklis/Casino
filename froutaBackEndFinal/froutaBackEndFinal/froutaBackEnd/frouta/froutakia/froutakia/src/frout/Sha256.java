package frout;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;


public final class Sha256 {

    private Sha256() {
    }

    // Διαχειρίζεται αίτημα worker και επιστρέφει random αριθμό + hash
    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes());
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
