package ma.copro.disk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import ma.copro.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Supprime les fichiers les plus anciens du stockage local quand le disque atteint le seuil de protection.
 */
@Component
public class DiskGuard {

    private static final Logger log = LoggerFactory.getLogger(DiskGuard.class);

    private final Path root;

    public DiskGuard(StorageProperties properties) {
        this.root = Path.of(properties.uploadDir()).toAbsolutePath().normalize();
    }

    public double usagePercent() {
        try {
            var store = Files.getFileStore(root);
            long total = store.getTotalSpace();
            if (total <= 0) {
                return 0;
            }
            long usable = store.getUsableSpace();
            return (total - usable) * 100.0 / total;
        } catch (IOException exception) {
            throw new IllegalStateException("Impossible de lire l'utilisation du disque pour " + root, exception);
        }
    }

    public CleanupResult deleteOldestUntilBelow(double maxPercent) {
        List<StoredFile> files = listFiles();
        int deleted = 0;
        long freed = 0;
        for (StoredFile file : files) {
            if (usagePercent() < maxPercent) {
                break;
            }
            try {
                long size = Files.size(file.path());
                Files.deleteIfExists(file.path());
                deleted++;
                freed += size;
                log.info("DiskGuard : suppression de {} ({} octets, modifie le {})",
                        root.relativize(file.path()), size, file.lastModified());
            } catch (IOException exception) {
                log.warn("DiskGuard : impossible de supprimer {} : {}", file.path(), exception.getMessage());
            }
        }
        return new CleanupResult(deleted, freed);
    }

    private List<StoredFile> listFiles() {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<StoredFile> files = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            paths.filter(Files::isRegularFile).forEach(path -> {
                try {
                    files.add(new StoredFile(path, Files.getLastModifiedTime(path)));
                } catch (IOException ignored) {
                    // Fichier supprime pendant le parcours.
                }
            });
        } catch (IOException exception) {
            log.warn("DiskGuard : impossible de parcourir {} : {}", root, exception.getMessage());
            return List.of();
        }
        files.sort(Comparator.comparing(StoredFile::lastModified).thenComparing(file -> file.path().toString()));
        return files;
    }

    public record CleanupResult(int deletedFiles, long freedBytes) {
    }

    private record StoredFile(Path path, FileTime lastModified) {
    }
}
