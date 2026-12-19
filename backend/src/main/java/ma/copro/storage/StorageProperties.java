package ma.copro.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Stockage des fichiers : local (volume Docker) ou Cloudflare R2.
 *
 * @param type               local ou r2
 * @param uploadDir          repertoire racine des fichiers en mode local
 * @param maxImageDimension  largeur ou hauteur maximale de l'image conservee
 * @param thumbnailDimension largeur ou hauteur maximale de la miniature
 * @param r2Endpoint         endpoint S3 de Cloudflare R2
 * @param r2Bucket           nom du bucket R2
 * @param r2AccessKeyId      cle d'acces R2
 * @param r2SecretAccessKey  secret d'acces R2
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String type, String uploadDir, int maxImageDimension, int thumbnailDimension,
                                String r2Endpoint, String r2Bucket, String r2AccessKeyId,
                                String r2SecretAccessKey) {
}
