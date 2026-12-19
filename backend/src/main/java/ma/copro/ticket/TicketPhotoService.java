package ma.copro.ticket;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.UUID;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import ma.copro.storage.FileStorage;
import ma.copro.storage.StorageProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stocke les photos des tickets : l'image est re-encodee en JPEG (compression, EXIF retire)
 * et une miniature est generee. Les fichiers sont stockes via FileStorage (local ou R2).
 */
@Service
public class TicketPhotoService {

    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final float PHOTO_QUALITY = 0.82f;
    private static final float THUMB_QUALITY = 0.72f;

    private final JdbcClient jdbc;
    private final FileStorage storage;
    private final StorageProperties properties;

    public TicketPhotoService(JdbcClient jdbc, FileStorage storage, StorageProperties properties) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.properties = properties;
    }

    public TicketController.PieceJointeView ajouter(UUID ticketId, MultipartFile file, String auteurId) {
        String statut = jdbc.sql("select statut from ticket where id = cast(:id as uuid)")
                .param("id", ticketId.toString())
                .query(String.class)
                .optional().orElse(null);
        if (statut == null) {
            throw new PhotoException(404, "Ticket introuvable");
        }
        if (file == null || file.isEmpty()) {
            throw new PhotoException(400, "Aucun fichier envoye");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new PhotoException(400, "Fichier trop volumineux (10 Mo maximum)");
        }

        byte[] source;
        try {
            source = file.getBytes();
        } catch (IOException exception) {
            throw new PhotoException(400, "Impossible de lire le fichier");
        }

        BufferedImage image = decode(source);
        if (image == null) {
            throw new PhotoException(400, "Format d'image non pris en charge (JPEG ou PNG)");
        }

        Resized main = resize(image, properties.maxImageDimension());
        Resized thumb = resize(image, properties.thumbnailDimension());
        byte[] mainBytes = encodeJpeg(main.image(), PHOTO_QUALITY);
        byte[] thumbBytes = encodeJpeg(thumb.image(), THUMB_QUALITY);

        UUID pieceId = UUID.randomUUID();
        String storageKey = "tickets/" + ticketId + "/" + pieceId + ".jpg";
        String thumbnailKey = "tickets/" + ticketId + "/" + pieceId + "-thumb.jpg";
        String url = "/api/tickets/" + ticketId + "/pieces/" + pieceId;
        String nomFichier = cleanName(file.getOriginalFilename());

        storage.store(storageKey, mainBytes, "image/jpeg");
        try {
            storage.store(thumbnailKey, thumbBytes, "image/jpeg");
            jdbc.sql("""
                            insert into ticket_piece_jointe
                                (id, ticket_id, nom_fichier, url, storage_key, thumbnail_key, content_type,
                                 taille_octets, largeur, hauteur)
                            values (cast(:id as uuid), cast(:ticketId as uuid), :nom, :url, :storageKey,
                                    :thumbnailKey, 'image/jpeg', :taille, :largeur, :hauteur)
                            """)
                    .param("id", pieceId.toString())
                    .param("ticketId", ticketId.toString())
                    .param("nom", nomFichier)
                    .param("url", url)
                    .param("storageKey", storageKey)
                    .param("thumbnailKey", thumbnailKey)
                    .param("taille", mainBytes.length)
                    .param("largeur", main.width())
                    .param("hauteur", main.height())
                    .update();
        } catch (RuntimeException exception) {
            storage.deleteQuietly(storageKey);
            storage.deleteQuietly(thumbnailKey);
            throw exception;
        }

        if (auteurId != null) {
            jdbc.sql("insert into ticket_historique (id, ticket_id, nouveau_statut, commentaire, auteur_id) "
                            + "values (cast(:id as uuid), cast(:ticketId as uuid), :statut, :commentaire, cast(:auteur as uuid))")
                    .param("id", UUID.randomUUID().toString())
                    .param("ticketId", ticketId.toString())
                    .param("statut", statut)
                    .param("commentaire", "Photo ajoutee : " + nomFichier)
                    .param("auteur", auteurId)
                    .update();
        }

        return new TicketController.PieceJointeView(pieceId, nomFichier, url, url + "/thumbnail", "image/jpeg",
                mainBytes.length, main.width(), main.height());
    }

    public Optional<StoredPiece> charger(UUID ticketId, UUID pieceId, boolean miniature) {
        return jdbc.sql("""
                        select storage_key, thumbnail_key, content_type
                        from ticket_piece_jointe
                        where id = cast(:pieceId as uuid) and ticket_id = cast(:ticketId as uuid)
                        """)
                .param("pieceId", pieceId.toString())
                .param("ticketId", ticketId.toString())
                .query((rs, n) -> new PieceKeys(rs.getString("storage_key"), rs.getString("thumbnail_key"),
                        rs.getString("content_type")))
                .optional()
                .flatMap(keys -> {
                    String key = miniature ? keys.thumbnailKey() : keys.storageKey();
                    if (key == null || key.isBlank()) {
                        return Optional.empty();
                    }
                    String contentType = miniature ? "image/jpeg" : keys.contentType();
                    return storage.load(key).map(bytes -> new StoredPiece(bytes, contentType));
                });
    }

    private static BufferedImage decode(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException exception) {
            return null;
        }
    }

    private static Resized resize(BufferedImage source, int maxDimension) {
        int width = source.getWidth();
        int height = source.getHeight();
        double scale = Math.min(1.0, (double) maxDimension / Math.max(width, height));
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));

        BufferedImage output = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = output.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, targetWidth, targetHeight);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return new Resized(output, targetWidth, targetHeight);
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            throw new PhotoException(500, "Encodeur JPEG indisponible");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), param);
            stream.flush();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new PhotoException(500, "Echec de la compression de l'image");
        } finally {
            writer.dispose();
        }
    }

    private static String cleanName(String original) {
        String name = original == null ? "" : original.replaceAll("[\\\\/\\r\\n\\t]", "_").trim();
        if (name.isBlank()) {
            name = "photo.jpg";
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private record Resized(BufferedImage image, int width, int height) {
    }

    private record PieceKeys(String storageKey, String thumbnailKey, String contentType) {
    }

    public record StoredPiece(byte[] bytes, String contentType) {
    }

    public static class PhotoException extends RuntimeException {

        private final int status;

        public PhotoException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
