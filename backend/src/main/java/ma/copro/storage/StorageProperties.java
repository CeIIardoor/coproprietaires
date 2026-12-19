package ma.copro.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Stockage des fichiers sur disque (volume Docker).
 *
 * @param uploadDir          repertoire racine des fichiers
 * @param maxImageDimension  largeur ou hauteur maximale de l'image conservee
 * @param thumbnailDimension largeur ou hauteur maximale de la miniature
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String uploadDir, int maxImageDimension, int thumbnailDimension) {
}
