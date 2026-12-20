package ma.copro.email;

/**
 * Frontiere d'envoi d'email. L'implementation ne lance pas d'exception quand le fournisseur
 * est indisponible : l'appelant enregistre l'echec dans le journal sans annuler la relance.
 */
public interface EmailSender {

    EmailSendResult sendRelance(RelanceEmail email);

    EmailSendResult sendNotification(String recipientEmail, String subject, String textBody);
}
