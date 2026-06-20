package com.example.myfrouta.util;

public final class DiceMultiplierUtils {
    private static final double[] LOW_MULTIPLIERS =
            {0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5};
    private static final double[] MEDIUM_MULTIPLIERS =
            {0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5};
    private static final double[] HIGH_MULTIPLIERS =
            {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5};

    private DiceMultiplierUtils() {
    }

    public static Profile forRiskLevel(String riskLevel) {
        if ("medium".equalsIgnoreCase(riskLevel)) {
            return new Profile(MEDIUM_MULTIPLIERS, 20.0);
        }
        if ("high".equalsIgnoreCase(riskLevel)) {
            return new Profile(HIGH_MULTIPLIERS, 40.0);
        }

        return new Profile(LOW_MULTIPLIERS, 10.0);
    }

    public static final class Profile {
        private final double[] multipliers;
        private final double jackpotMultiplier;

        private Profile(double[] multipliers, double jackpotMultiplier) {
            this.multipliers = multipliers.clone();
            this.jackpotMultiplier = jackpotMultiplier;
        }

        public double[] getMultipliers() {
            return multipliers.clone();
        }

        public double getJackpotMultiplier() {
            return jackpotMultiplier;
        }
    }
}
