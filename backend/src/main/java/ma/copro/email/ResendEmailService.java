package ma.copro.email;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Envoi des emails via l'API Resend (POST /emails), comme dans famonero.
 */
@Service
public class ResendEmailService implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailService.class);
    private static final int MAX_ERROR_BODY = 500;

    private final EmailProperties properties;
    private final RestClient restClient;

    public ResendEmailService(EmailProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
    }

    @Override
    public EmailSendResult sendRelance(RelanceEmail email) {
        return send(email.recipientEmail(), email.subject(), email.textBody(), email.htmlBody());
    }

    @Override
    public EmailSendResult sendNotification(String recipientEmail, String subject, String textBody) {
        return send(recipientEmail, subject, textBody, null);
    }

    private EmailSendResult send(String recipientEmail, String subject, String textBody, String htmlBody) {
        if (!properties.enabled()) {
            log.debug("Email desactive ; message non envoye a {}", recipientEmail);
            return EmailSendResult.notSent("disabled");
        }
        if (!properties.configured()) {
            log.warn("Resend non configure (RESEND_API_KEY/EMAIL_FROM) ; message non envoye");
            return EmailSendResult.notSent("not_configured");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", properties.from());
        payload.put("to", List.of(recipientEmail));
        payload.put("subject", subject);
        payload.put("text", textBody);
        if (StringUtils.hasText(htmlBody)) {
            payload.put("html", htmlBody);
        }
        if (StringUtils.hasText(properties.replyTo())) {
            payload.put("reply_to", properties.replyTo());
        }

        try {
            ResponseEntity<Map<String, Object>> response = restClient.post()
                    .uri("/emails")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    });
            Object id = response.getBody() == null ? null : response.getBody().get("id");
            log.info("Email envoye via Resend a {}", recipientEmail);
            return EmailSendResult.accepted(id == null ? null : id.toString());
        } catch (RestClientResponseException exception) {
            log.warn("Resend a refuse l'email : status={} body={}",
                    exception.getStatusCode(), truncate(exception.getResponseBodyAsString()));
            return EmailSendResult.notSent("provider_error");
        } catch (RestClientException exception) {
            log.warn("Impossible de joindre Resend pour l'email : {}", exception.getMessage());
            return EmailSendResult.notSent("provider_error");
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= MAX_ERROR_BODY ? value : value.substring(0, MAX_ERROR_BODY) + "...";
    }
}
