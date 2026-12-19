package ma.copro.sms;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Envoi des relances par SMS via l'API Sent v3. Si SENT_TEMPLATE_ID est configure,
 * le message part avec ce modele approuve ; sinon le texte libre est utilise.
 */
@Service
public class SentSmsService implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(SentSmsService.class);
    private static final int MAX_ERROR_BODY = 500;

    private final SmsProperties properties;
    private final RestClient restClient;

    public SentSmsService(SmsProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
    }

    @Override
    public SmsSendResult sendRelance(SmsMessage message) {
        if (!properties.enabled()) {
            log.debug("SMS desactive ; relance non envoyee a {}", message.recipientPhone());
            return SmsSendResult.notSent("disabled");
        }
        if (!properties.configured()) {
            log.warn("Sent non configure (SENT_API_KEY) ; relance SMS non envoyee");
            return SmsSendResult.notSent("not_configured");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", List.of(message.recipientPhone()));
        payload.put("channel", List.of("sms"));
        if (StringUtils.hasText(properties.templateId())) {
            Map<String, Object> template = new LinkedHashMap<>();
            template.put("id", properties.templateId());
            if (message.parameters() != null && !message.parameters().isEmpty()) {
                template.put("parameters", message.parameters());
            }
            payload.put("template", template);
        } else {
            payload.put("text", message.body());
        }
        if (StringUtils.hasText(properties.fromNumber())) {
            payload.put("channels", Map.of("sms", List.of(Map.of("from", List.of(properties.fromNumber())))));
        }
        if (properties.sandbox()) {
            payload.put("sandbox", true);
        }

        try {
            ResponseEntity<Map<String, Object>> response = restClient.post()
                    .uri("/v3/messages")
                    .header("x-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    });
            String messageId = extractMessageId(response.getBody());
            log.info("Relance envoyee par SMS via Sent a {}", message.recipientPhone());
            return SmsSendResult.accepted(messageId);
        } catch (RestClientResponseException exception) {
            log.warn("Sent a refuse la relance SMS : status={} body={}",
                    exception.getStatusCode(), truncate(exception.getResponseBodyAsString()));
            return SmsSendResult.notSent("provider_error");
        } catch (RestClientException exception) {
            log.warn("Impossible de joindre Sent pour la relance SMS : {}", exception.getMessage());
            return SmsSendResult.notSent("provider_error");
        }
    }

    private static String extractMessageId(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object data = body.get("data");
        if (data instanceof Map<?, ?> dataMap) {
            Object recipients = dataMap.get("recipients");
            if (recipients instanceof List<?> list && !list.isEmpty() && list.getFirst() instanceof Map<?, ?> first) {
                Object id = first.get("message_id");
                return id == null ? null : id.toString();
            }
        }
        return null;
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= MAX_ERROR_BODY ? value : value.substring(0, MAX_ERROR_BODY) + "...";
    }
}
