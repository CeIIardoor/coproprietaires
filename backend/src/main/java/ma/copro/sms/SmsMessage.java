package ma.copro.sms;

import java.util.Map;

public record SmsMessage(String recipientPhone, String body, Map<String, String> parameters) {
}
