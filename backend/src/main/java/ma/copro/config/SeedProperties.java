package ma.copro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param enabled  cree les comptes de demonstration au demarrage
 * @param password mot de passe commun des comptes de demonstration
 */
@ConfigurationProperties(prefix = "app.seed")
public record SeedProperties(boolean enabled, String password) {
}
