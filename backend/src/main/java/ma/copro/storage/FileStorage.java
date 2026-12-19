package ma.copro.storage;

import java.util.Optional;

/**
 * Abstraction du stockage des fichiers. Les cles sont generees par l'application (UUID),
 * jamais fournies par le client.
 */
public interface FileStorage {

    void store(String key, byte[] data, String contentType);

    Optional<byte[]> load(String key);

    void deleteQuietly(String key);
}
