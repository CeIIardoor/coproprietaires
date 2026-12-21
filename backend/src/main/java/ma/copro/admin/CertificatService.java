package ma.copro.admin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

import ma.copro.config.CertQueueProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Demande a l'hote (service systemd copro-cert-agent) d'ajouter le sous-domaine
 * d'un nouvel immeuble au certificat Let's Encrypt, puis attend le resultat.
 * Depose {@code <slug>.req} dans le dossier partage et lit {@code <slug>.result}.
 */
@Service
public class CertificatService {

    private static final Logger log = LoggerFactory.getLogger(CertificatService.class);
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]([a-z0-9-]*[a-z0-9])?$");
    private static final String DEFAULT_DIR = "/var/lib/copro/cert-queue";
    private static final int DEFAULT_TIMEOUT_SECONDS = 90;

    private final CertQueueProperties properties;

    public CertificatService(CertQueueProperties properties) {
        this.properties = properties;
    }

    public CertificatResult request(String slug) {
        if (slug == null || !SLUG.matcher(slug).matches()) {
            return new CertificatResult(false, "Slug invalide");
        }
        String dir = properties.dir() == null || properties.dir().isBlank()
                ? DEFAULT_DIR : properties.dir().trim();
        int timeout = properties.timeoutSeconds() > 0 ? properties.timeoutSeconds() : DEFAULT_TIMEOUT_SECONDS;
        Path queue = Path.of(dir);
        Path req = queue.resolve(slug + ".req");
        Path reqTmp = queue.resolve(slug + ".req.tmp");
        Path result = queue.resolve(slug + ".result");
        try {
            Files.createDirectories(queue);
            Files.deleteIfExists(result);
            Files.writeString(reqTmp, slug + "\n", StandardCharsets.UTF_8);
            Files.move(reqTmp, req, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            long deadline = System.nanoTime() + timeout * 1_000_000_000L;
            while (System.nanoTime() < deadline) {
                if (Files.exists(result)) {
                    String text = Files.readString(result, StandardCharsets.UTF_8).trim();
                    Files.deleteIfExists(result);
                    if ("OK".equals(text)) {
                        return new CertificatResult(true, "Certificat HTTPS cree pour " + slug + ".");
                    }
                    String message = text.startsWith("ERROR:")
                            ? text.substring("ERROR:".length()).trim()
                            : text;
                    log.warn("Certificat non cree pour {} : {}", slug, message);
                    return new CertificatResult(false,
                            message.isEmpty() ? "Le certificat n'a pas ete cree." : message);
                }
                Thread.sleep(500);
            }
            Files.deleteIfExists(req);
            return new CertificatResult(false,
                    "La demande de certificat prend trop de temps. Utiliser la commande manuelle.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CertificatResult(false, "Demande de certificat interrompue.");
        } catch (IOException e) {
            log.warn("File de certificat inaccessible ({}): {}", queue, e.getMessage());
            return new CertificatResult(false, "File de certificat inaccessible sur le serveur.");
        }
    }

    public record CertificatResult(boolean ok, String message) {
    }
}
