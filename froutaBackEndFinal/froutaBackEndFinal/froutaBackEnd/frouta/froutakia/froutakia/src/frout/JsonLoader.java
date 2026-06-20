package frout;

import org.json.JSONObject;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

public class JsonLoader {

    public static Game loadGame(String path) {
        try {
            Path jsonPath = Paths.get(path);
            String info = new String(Files.readAllBytes(jsonPath));
            JSONObject obj = new JSONObject(info);

            String gameName = obj.getString("GameName");
            String provider = obj.getString("ProviderName");
            int stars = obj.getInt("Stars");
            int votes = obj.getInt("NoOfVotes");
            String logo = obj.getString("GameLogo");
            String logoBase64 = resolveGameLogo(jsonPath, logo);
            double minBet = obj.getDouble("MinBet");
            double maxBet = obj.getDouble("MaxBet");
            String risk = obj.getString("RiskLevel");
            String hash = obj.getString("HashKey");

            return new Game(gameName, provider, stars, votes, logoBase64, minBet, maxBet, risk, hash);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    private static String resolveGameLogo(Path jsonPath, String logo) {
        if (logo == null || logo.trim().isEmpty()) {
            return logo;
        }

        Path imagePath = Paths.get(logo);
        if (!imagePath.isAbsolute()) {
            imagePath = jsonPath.getParent().resolve(logo).normalize();
        }

        if (!Files.isRegularFile(imagePath)) {
            return logo;
        }

        String base64Logo = getImageAsBase64(imagePath.toString());
        return base64Logo == null ? logo : base64Logo;
    }

    public static String getImageAsBase64(String image) {
        try (FileInputStream fis = new FileInputStream(image)) {
            byte[] imageBytes = fis.readAllBytes();
            return Base64.getEncoder().encodeToString(imageBytes);
        } catch (Exception e) {
            return null;
        }
    }
}
