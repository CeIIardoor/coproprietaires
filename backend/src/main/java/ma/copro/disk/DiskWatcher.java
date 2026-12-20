package ma.copro.disk;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import ma.copro.email.EmailSendResult;
import ma.copro.email.EmailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Verifie l'utilisation du disque : alerte par email au seuil d'alerte,
 * et lance DiskGuard au seuil de protection.
 */
@Component
public class DiskWatcher {

    private static final Logger log = LoggerFactory.getLogger(DiskWatcher.class);

    private final DiskGuard diskGuard;
    private final DiskProperties properties;
    private final EmailSender emailSender;
    private final AtomicBoolean alertSent = new AtomicBoolean(false);

    public DiskWatcher(DiskGuard diskGuard, DiskProperties properties, EmailSender emailSender) {
        this.diskGuard = diskGuard;
        this.properties = properties;
        this.emailSender = emailSender;
    }

    @Scheduled(fixedDelayString = "${app.disk.check-interval-ms:300000}")
    public void check() {
        if (!properties.enabled()) {
            return;
        }
        double usage;
        try {
            usage = diskGuard.usagePercent();
        } catch (RuntimeException exception) {
            log.warn("DiskWatcher : {}", exception.getMessage());
            return;
        }

        DiskGuard.CleanupResult cleanup = new DiskGuard.CleanupResult(0, 0);
        if (usage >= properties.guardPercent()) {
            log.warn("DiskWatcher : disque a {} % (seuil de protection {} %), suppression des fichiers les plus anciens",
                    formatPercent(usage), properties.guardPercent());
            cleanup = diskGuard.deleteOldestUntilBelow(properties.guardPercent());
            try {
                usage = diskGuard.usagePercent();
            } catch (RuntimeException exception) {
                log.warn("DiskWatcher : {}", exception.getMessage());
            }
            log.warn("DiskGuard : {} fichier(s) supprime(s), {} octets liberes ; disque a {} %",
                    cleanup.deletedFiles(), cleanup.freedBytes(), formatPercent(usage));
        }

        if (usage >= properties.alertPercent()) {
            if (alertSent.get()) {
                log.debug("DiskWatcher : disque a {} %, alerte deja envoyee", formatPercent(usage));
                return;
            }
            if (sendAlert(usage, cleanup)) {
                alertSent.set(true);
            }
        } else if (alertSent.get()) {
            alertSent.set(false);
            log.info("DiskWatcher : disque repasse sous {} % ({})", properties.alertPercent(), formatPercent(usage));
        }
    }

    private boolean sendAlert(double usage, DiskGuard.CleanupResult cleanup) {
        String recipient = properties.alertEmail();
        if (!StringUtils.hasText(recipient)) {
            log.warn("DiskWatcher : aucune adresse d'alerte configuree (DISK_ALERT_EMAIL)");
            return false;
        }
        String subject = "Alerte disque : stockage a " + formatPercent(usage) + " %";
        StringBuilder body = new StringBuilder()
                .append("Bonjour,\n\n")
                .append("Le disque du serveur Coproprietaires a atteint ").append(formatPercent(usage)).append(" %.\n\n")
                .append("Seuil d'alerte : ").append(properties.alertPercent()).append(" %\n")
                .append("Seuil de suppression automatique : ").append(properties.guardPercent()).append(" %\n");
        if (cleanup.deletedFiles() > 0) {
            body.append("Fichiers les plus anciens supprimes automatiquement : ").append(cleanup.deletedFiles())
                    .append(" (").append(cleanup.freedBytes()).append(" octets liberes)\n");
        }
        body.append("\nSurveillance du stockage local des photos de tickets.\n");
        EmailSendResult result = emailSender.sendNotification(recipient, subject, body.toString());
        if (result.accepted()) {
            log.warn("DiskWatcher : alerte disque envoyee par email a {} ({} %)", recipient, formatPercent(usage));
            return true;
        }
        log.warn("DiskWatcher : alerte disque non envoyee a {} ({})", recipient, result.failureReason());
        return false;
    }

    private static String formatPercent(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
