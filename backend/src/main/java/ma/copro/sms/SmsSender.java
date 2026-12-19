package ma.copro.sms;

/**
 * Frontiere d'envoi de SMS. L'implementation renvoie un resultat, elle ne lance pas
 * d'exception : l'appelant journalise l'echec sans annuler la relance.
 */
public interface SmsSender {

    SmsSendResult sendRelance(SmsMessage message);
}
