package ma.copro.email;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Envoi d'email transactionnel via Resend (meme fournisseur que le projet famonero).
 * Sans cle API, l'envoi est ignore et le journal enregistre NON_CONFIGURE.
 */
@ConfigurationProperties(prefix = "app.email")
public record EmailProperties(boolean enabled, String apiKey, String from, String replyTo, String baseUrl,
                              String appUrl) {

    public boolean configured() {
        return enabled && StringUtils.hasText(apiKey) && StringUtils.hasText(from);
    }
}
