package ma.copro.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import ma.copro.email.EmailProperties;
import ma.copro.email.EmailSendResult;
import ma.copro.email.EmailSender;
import ma.copro.email.RelanceEmail;
import ma.copro.sms.SmsMessage;
import ma.copro.sms.SmsProperties;
import ma.copro.sms.SmsSendResult;
import ma.copro.sms.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

/**
 * Envoie une relance par email ou SMS et ecrit chaque tentative dans relance_envoi.
 * Un echec d'envoi n'annule pas la relance : le statut est enregistre dans le journal.
 */
@Service
public class RelanceNotifier {

    private static final Logger log = LoggerFactory.getLogger(RelanceNotifier.class);
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final EmailSender emailSender;
    private final SmsSender smsSender;
    private final EmailProperties emailProperties;
    private final SmsProperties smsProperties;

    public RelanceNotifier(JdbcClient jdbc, EmailSender emailSender, SmsSender smsSender,
                           EmailProperties emailProperties, SmsProperties smsProperties) {
        this.jdbc = jdbc;
        this.emailSender = emailSender;
        this.smsSender = smsSender;
        this.emailProperties = emailProperties;
        this.smsProperties = smsProperties;
    }

    public EnvoiResult envoyer(UUID relanceId, UUID ligneId, int niveau, String canal) {
        LigneRelance ligne = jdbc.sql("""
                        select coalesce(nullif(trim(concat_ws(' ', c.prenom, c.nom)), ''), 'Coproprietaire') as nom,
                               c.email, c.telephone,
                               lot.numero as lot_numero,
                               a.libelle as appel_libelle,
                               a.date_limite,
                               i.nom as immeuble_nom,
                               l.montant,
                               coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0) as paye
                        from appel_fonds_ligne l
                        join appel_fonds a on a.id = l.appel_fonds_id
                        join immeuble i on i.id = a.immeuble_id
                        join lot on lot.id = l.lot_id
                        left join proprietaire_lot pl on pl.lot_id = l.lot_id
                            and (pl.date_fin is null or pl.date_fin >= current_date)
                        left join coproprietaire c on c.id = pl.coproprietaire_id
                        where l.id = cast(:ligneId as uuid)
                        order by pl.date_debut desc nulls last
                        limit 1
                        """)
                .param("ligneId", ligneId.toString())
                .query((rs, n) -> new LigneRelance(
                        rs.getString("nom"),
                        rs.getString("email"),
                        rs.getString("telephone"),
                        rs.getString("lot_numero"),
                        rs.getString("appel_libelle"),
                        rs.getObject("date_limite", LocalDate.class),
                        rs.getString("immeuble_nom"),
                        rs.getBigDecimal("montant"),
                        rs.getBigDecimal("paye")))
                .single();

        BigDecimal reste = ligne.montant().subtract(ligne.paye()).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        long joursRetard = ligne.dateLimite().isBefore(LocalDate.now())
                ? ChronoUnit.DAYS.between(ligne.dateLimite(), LocalDate.now())
                : 0;
        String libelleNiveau = libelleNiveau(niveau);
        String sujet = "Relance niveau " + niveau + " - " + ligne.appelLibelle() + " (" + ligne.immeubleNom() + ")";

        if ("EMAIL".equals(canal)) {
            return envoyerEmail(relanceId, niveau, canal, ligne, reste, joursRetard, libelleNiveau, sujet);
        }
        return envoyerSms(relanceId, niveau, canal, ligne, reste, joursRetard, libelleNiveau, sujet);
    }

    private EnvoiResult envoyerEmail(UUID relanceId, int niveau, String canal, LigneRelance ligne, BigDecimal reste,
                                     long joursRetard, String libelleNiveau, String sujet) {
        String texte = texteEmail(ligne, reste, joursRetard, libelleNiveau);
        String html = htmlEmail(ligne, reste, joursRetard, libelleNiveau);
        String destinataire = ligne.email() == null ? null : ligne.email().trim();
        if (!StringUtils.hasText(destinataire)) {
            return journaliser(relanceId, canal, "RESEND", null, sujet, texte, "DESTINATAIRE_ABSENT", null,
                    "Aucune adresse email");
        }
        RelanceEmail email = new RelanceEmail(destinataire, ligne.nom(), sujet, texte, html);
        EmailSendResult result = emailSender.sendRelance(email);
        if (result.accepted()) {
            return journaliser(relanceId, canal, "RESEND", destinataire, sujet, texte, "ENVOYE",
                    result.providerEmailId(), null);
        }
        String statut = "not_configured".equals(result.failureReason()) || "disabled".equals(result.failureReason())
                ? "NON_CONFIGURE" : "ECHEC";
        return journaliser(relanceId, canal, "RESEND", destinataire, sujet, texte, statut, null,
                result.failureReason());
    }

    private EnvoiResult envoyerSms(UUID relanceId, int niveau, String canal, LigneRelance ligne, BigDecimal reste,
                                   long joursRetard, String libelleNiveau, String sujet) {
        String texte = texteSms(ligne, reste, joursRetard, libelleNiveau);
        String telephone = normaliserTelephone(ligne.telephone());
        if (!StringUtils.hasText(telephone)) {
            return journaliser(relanceId, canal, "SENT", null, sujet, texte, "DESTINATAIRE_ABSENT", null,
                    ligne.telephone() == null ? "Aucun telephone" : "Numero de telephone invalide");
        }
        Map<String, String> parametres = new LinkedHashMap<>();
        parametres.put("nom", ligne.nom());
        parametres.put("immeuble", ligne.immeubleNom());
        parametres.put("lot", ligne.lotNumero());
        parametres.put("appel", ligne.appelLibelle());
        parametres.put("reste", reste.toPlainString());
        parametres.put("echeance", ligne.dateLimite().format(DATE_FR));
        parametres.put("niveau", String.valueOf(niveau));
        SmsSendResult result = smsSender.sendRelance(new SmsMessage(telephone, texte, parametres));
        if (result.accepted()) {
            return journaliser(relanceId, canal, "SENT", telephone, sujet, texte, "ENVOYE",
                    result.providerMessageId(), null);
        }
        String statut = "not_configured".equals(result.failureReason()) || "disabled".equals(result.failureReason())
                ? "NON_CONFIGURE" : "ECHEC";
        return journaliser(relanceId, canal, "SENT", telephone, sujet, texte, statut, null,
                result.failureReason());
    }

    private EnvoiResult journaliser(UUID relanceId, String canal, String fournisseur, String destinataire, String sujet,
                                    String contenu, String statut, String fournisseurMessageId, String erreur) {
        UUID envoiId = UUID.randomUUID();
        jdbc.sql("""
                        insert into relance_envoi
                            (id, relance_id, canal, fournisseur, destinataire, sujet, contenu, statut,
                             fournisseur_message_id, erreur)
                        values (cast(:id as uuid), cast(:relanceId as uuid), :canal, :fournisseur, :destinataire,
                                :sujet, :contenu, :statut, :messageId, :erreur)
                        """)
                .param("id", envoiId.toString())
                .param("relanceId", relanceId.toString())
                .param("canal", canal)
                .param("fournisseur", fournisseur)
                .param("destinataire", destinataire)
                .param("sujet", sujet.length() > 255 ? sujet.substring(0, 255) : sujet)
                .param("contenu", contenu)
                .param("statut", statut)
                .param("messageId", fournisseurMessageId)
                .param("erreur", erreur == null ? null : erreur.length() > 500 ? erreur.substring(0, 500) : erreur)
                .update();
        if (!"ENVOYE".equals(statut)) {
            log.warn("Relance {} non envoyee ({}, {}): {}", relanceId, canal, statut, erreur);
        }
        return new EnvoiResult(envoiId, canal, statut, destinataire, fournisseur, fournisseurMessageId, erreur);
    }

    private static String libelleNiveau(int niveau) {
        return switch (niveau) {
            case 1 -> "Rappel amiable";
            case 2 -> "Deuxieme relance";
            default -> "Derniere relance avant poursuites";
        };
    }

    private static String texteEmail(LigneRelance ligne, BigDecimal reste, long joursRetard, String libelleNiveau) {
        String retard = joursRetard > 0 ? " (" + joursRetard + " jours de retard)" : "";
        return """
                Bonjour %s,

                %s : un montant de %s MAD reste a payer.

                Immeuble : %s
                Lot : %s
                Appel de fonds : %s
                Montant restant du : %s MAD
                Echeance : %s%s

                Merci de regulariser votre situation aupres du syndic.
                """.formatted(ligne.nom(), libelleNiveau, reste.toPlainString(), ligne.immeubleNom(),
                ligne.lotNumero(), ligne.appelLibelle(), reste.toPlainString(),
                ligne.dateLimite().format(DATE_FR), retard);
    }

    private static String htmlEmail(LigneRelance ligne, BigDecimal reste, long joursRetard, String libelleNiveau) {
        String nom = HtmlUtils.htmlEscape(ligne.nom());
        String immeuble = HtmlUtils.htmlEscape(ligne.immeubleNom());
        String lot = HtmlUtils.htmlEscape(ligne.lotNumero());
        String appel = HtmlUtils.htmlEscape(ligne.appelLibelle());
        String niveau = HtmlUtils.htmlEscape(libelleNiveau);
        String echeance = HtmlUtils.htmlEscape(ligne.dateLimite().format(DATE_FR));
        String retard = joursRetard > 0 ? " (" + joursRetard + " jours de retard)" : "";
        return """
                <!doctype html>
                <html lang="fr">
                <body style="font-family: system-ui, sans-serif; color: #1f2937; line-height: 1.5;">
                  <h1 style="font-size: 20px;">%s</h1>
                  <p>Bonjour %s,</p>
                  <p>Un montant de <strong>%s MAD</strong> reste a payer pour votre lot.</p>
                  <table style="border-collapse: collapse;">
                    <tr><td style="padding: 2px 12px 2px 0; color: #6b7280;">Immeuble</td><td>%s</td></tr>
                    <tr><td style="padding: 2px 12px 2px 0; color: #6b7280;">Lot</td><td>%s</td></tr>
                    <tr><td style="padding: 2px 12px 2px 0; color: #6b7280;">Appel de fonds</td><td>%s</td></tr>
                    <tr><td style="padding: 2px 12px 2px 0; color: #6b7280;">Montant restant du</td><td><strong>%s MAD</strong></td></tr>
                    <tr><td style="padding: 2px 12px 2px 0; color: #6b7280;">Echeance</td><td>%s%s</td></tr>
                  </table>
                  <p>Merci de regulariser votre situation aupres du syndic.</p>
                  <p style="color: #6b7280; font-size: 13px;">Message envoye par le syndic de copropriete.</p>
                </body>
                </html>
                """.formatted(niveau, nom, reste.toPlainString(), immeuble, lot, appel, reste.toPlainString(),
                echeance, retard);
    }

    private static String texteSms(LigneRelance ligne, BigDecimal reste, long joursRetard, String libelleNiveau) {
        String message = "Copropriete " + ligne.immeubleNom() + " - Lot " + ligne.lotNumero() + " : "
                + reste.toPlainString() + " MAD restant dus pour " + ligne.appelLibelle()
                + " (echeance " + ligne.dateLimite().format(DATE_FR) + "). " + libelleNiveau
                + ". Merci de regulariser.";
        return message.length() > 320 ? message.substring(0, 317) + "..." : message;
    }

    static String normaliserTelephone(String brut) {
        if (brut == null) {
            return null;
        }
        String chiffres = brut.replaceAll("[^0-9+]", "");
        if (chiffres.startsWith("00")) {
            chiffres = "+" + chiffres.substring(2);
        }
        if (chiffres.startsWith("0")) {
            chiffres = "+212" + chiffres.substring(1);
        } else if (chiffres.startsWith("212")) {
            chiffres = "+" + chiffres;
        }
        if (!chiffres.startsWith("+") || chiffres.length() < 9 || chiffres.length() > 16) {
            return null;
        }
        return chiffres;
    }

    public record EnvoiResult(UUID id, String canal, String statut, String destinataire, String fournisseur,
                              String fournisseurMessageId, String erreur) {
    }

    private record LigneRelance(String nom, String email, String telephone, String lotNumero, String appelLibelle,
                                LocalDate dateLimite, String immeubleNom, BigDecimal montant, BigDecimal paye) {
    }
}
