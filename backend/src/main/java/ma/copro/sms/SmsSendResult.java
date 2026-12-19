package ma.copro.sms;

public record SmsSendResult(boolean accepted, String providerMessageId, String failureReason) {

    public static SmsSendResult accepted(String providerMessageId) {
        return new SmsSendResult(true, providerMessageId, null);
    }

    public static SmsSendResult notSent(String failureReason) {
        return new SmsSendResult(false, null, failureReason);
    }
}
