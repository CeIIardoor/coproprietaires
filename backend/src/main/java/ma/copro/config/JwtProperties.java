package ma.copro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secret        cle HMAC encodee en Base64 (au moins 32 octets)
 * @param issuer        emetteur du jeton
 * @param expiryMinutes duree de vie du jeton
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, String issuer, long expiryMinutes) {
}
