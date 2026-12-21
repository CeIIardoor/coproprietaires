package ma.copro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dossier partage avec l'hote pour demander les certificats des nouveaux sous-domaines.
 *
 * @param dir            dossier de la file (dans le conteneur : /var/lib/copro/cert-queue)
 * @param timeoutSeconds attente maximale de la reponse de l'hote
 */
@ConfigurationProperties(prefix = "app.cert-queue")
public record CertQueueProperties(String dir, int timeoutSeconds) {
}
