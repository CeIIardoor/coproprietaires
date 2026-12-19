package ma.copro.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Envoi de SMS via l'API Sent (POST /v3/messages). Sans cle API, l'envoi est ignore
 * et le journal enregistre NON_CONFIGURE.
 */
@ConfigurationProperties(prefix = "app.sms")
public record SmsProperties(boolean enabled, String apiKey, String templateId, String fromNumber, String baseUrl,
                            boolean sandbox) {

    public boolean configured() {
        return enabled && StringUtils.hasText(apiKey);
    }
}
