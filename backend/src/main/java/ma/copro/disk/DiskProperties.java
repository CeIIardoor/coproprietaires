package ma.copro.disk;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Surveillance du disque et protection de l'espace de stockage local.
 *
 * @param enabled         active la surveillance periodique
 * @param alertPercent    seuil d'alerte par email (%)
 * @param guardPercent    seuil de suppression des plus anciens fichiers (%)
 * @param checkIntervalMs intervalle entre deux verifications (ms)
 * @param alertEmail      destinataire de l'alerte email
 */
@ConfigurationProperties(prefix = "app.disk")
public record DiskProperties(boolean enabled, int alertPercent, int guardPercent, long checkIntervalMs,
                             String alertEmail) {
}
