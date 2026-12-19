package ma.copro.email;

/**
 * Resultat d'un envoi. Un identifiant absent signifie qu'aucun message n'a ete accepte ;
 * failureReason distingue desactivation, configuration absente et erreur du fournisseur.
 */
public record EmailSendResult(boolean accepted, String providerEmailId, String failureReason) {

    public static EmailSendResult accepted(String providerEmailId) {
        return new EmailSendResult(true, providerEmailId, null);
    }

    public static EmailSendResult notSent(String failureReason) {
        return new EmailSendResult(false, null, failureReason);
    }
}
