package frout.Requests;

import java.io.Serializable;

public class SearchRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String playerId;
    private String providerName;
    private Double minStars;
    private String riskLevel;
    private String betCategory;
    private String jobId;

    public SearchRequest(String playerId,
                         String providerName,
                         Double minStars,
                         String riskLevel,
                         String betCategory) {
        this.playerId = playerId;
        this.providerName = providerName;
        this.minStars = minStars;
        this.riskLevel = riskLevel;
        this.betCategory = betCategory;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getProviderName() {
        return providerName;
    }

    public Double getMinStars() {
        return minStars;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getBetCategory() {
        return betCategory;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }
}