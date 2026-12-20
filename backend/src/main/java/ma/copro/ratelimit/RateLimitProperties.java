package ma.copro.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limitation du nombre de requetes par adresse IP sur les routes /api.
 *
 * @param enabled active ou desactive la limitation
 * @param auth    limite des tentatives de connexion (POST /api/auth/login)
 * @param general limite des autres routes /api
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(boolean enabled, Limit auth, Limit general) {

    /**
     * @param maxRequests   nombre maximal de requetes par fenetre
     * @param windowSeconds duree de la fenetre en secondes
     */
    public record Limit(int maxRequests, long windowSeconds) {
    }
}
