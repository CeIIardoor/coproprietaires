package ma.copro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Compte administrateur de la plateforme (sous-domaine admin).
 * Cree au demarrage si ADMIN_EMAIL et ADMIN_PASSWORD sont definis et si le compte n'existe pas.
 */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(String email, String password) {
}
