package ma.copro.email;

public record RelanceEmail(String recipientEmail, String recipientName, String subject, String textBody,
                           String htmlBody) {
}
