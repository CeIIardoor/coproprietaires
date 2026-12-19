package ma.copro.storage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Stockage des fichiers sur Cloudflare R2 via l'API S3 (signature AWS Signature V4).
 * Aucun SDK n'est ajoute : le projet utilise le client HTTP du JDK comme pour les emails et SMS.
 */
@Component
@ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "r2")
public class R2FileStorage implements FileStorage {

    private static final String REGION = "auto";
    private static final String SERVICE = "s3";
    private static final String ALGORITHM = "AWS4-HMAC-SHA256";
    private static final String EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneOffset.UTC);

    private final URI endpoint;
    private final String host;
    private final String bucket;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final HttpClient httpClient;

    public R2FileStorage(StorageProperties properties) {
        String endpointValue = require(properties.r2Endpoint(), "R2_ENDPOINT");
        this.bucket = require(properties.r2Bucket(), "R2_BUCKET");
        this.accessKeyId = require(properties.r2AccessKeyId(), "R2_ACCESS_KEY_ID");
        this.secretAccessKey = require(properties.r2SecretAccessKey(), "R2_SECRET_ACCESS_KEY");
        URI parsed;
        try {
            parsed = URI.create(endpointValue.replaceAll("/+$", ""));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("R2_ENDPOINT n'est pas une URL valide", exception);
        }
        if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null) {
            throw new IllegalStateException("R2_ENDPOINT doit etre une URL https valide");
        }
        this.endpoint = parsed;
        this.host = parsed.getPort() == -1 || parsed.getPort() == 443
                ? parsed.getHost()
                : parsed.getHost() + ":" + parsed.getPort();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public void store(String key, byte[] data, String contentType) {
        HttpResponse<byte[]> response = send(signedRequest("PUT", key, data, contentType));
        if (response.statusCode() / 100 != 2) {
            throw new StorageException("Impossible d'enregistrer le fichier " + key
                    + " sur R2 (HTTP " + response.statusCode() + ")", null);
        }
    }

    @Override
    public Optional<byte[]> load(String key) {
        HttpResponse<byte[]> response = send(signedRequest("GET", key, null, null));
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            throw new StorageException("Impossible de lire le fichier " + key
                    + " sur R2 (HTTP " + response.statusCode() + ")", null);
        }
        return Optional.of(response.body());
    }

    @Override
    public void deleteQuietly(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            send(signedRequest("DELETE", key, null, null));
        } catch (RuntimeException ignored) {
            // Nettoyage best-effort apres un echec d'ecriture.
        }
    }

    private HttpRequest signedRequest(String method, String key, byte[] body, String contentType) {
        String path = endpoint.getRawPath().replaceAll("/+$", "") + "/" + encode(bucket) + "/" + encodeKey(key);
        URI uri = URI.create(endpoint.getScheme() + "://" + endpoint.getRawAuthority() + path);

        String payloadHash = body == null ? EMPTY_SHA256 : sha256Hex(body);
        Instant now = Instant.now();
        String amzDate = AMZ_DATE.format(now);
        String date = DATE_STAMP.format(now);

        Map<String, String> headers = new TreeMap<>();
        headers.put("host", host);
        headers.put("x-amz-content-sha256", payloadHash);
        headers.put("x-amz-date", amzDate);
        if (contentType != null && !contentType.isBlank()) {
            headers.put("content-type", contentType.trim());
        }

        StringBuilder canonicalHeaders = new StringBuilder();
        for (Map.Entry<String, String> header : headers.entrySet()) {
            canonicalHeaders.append(header.getKey()).append(':').append(header.getValue()).append('\n');
        }
        String signedHeaders = String.join(";", headers.keySet());
        String canonicalRequest = method + "\n"
                + path + "\n"
                + "\n"
                + canonicalHeaders
                + signedHeaders + "\n"
                + payloadHash;

        String scope = date + "/" + REGION + "/" + SERVICE + "/aws4_request";
        String stringToSign = ALGORITHM + "\n"
                + amzDate + "\n"
                + scope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        byte[] signingKey = hmac(hmac(hmac(hmac(
                ("AWS4" + secretAccessKey).getBytes(StandardCharsets.UTF_8), date), REGION), SERVICE), "aws4_request");
        String signature = HexFormat.of().formatHex(hmac(signingKey, stringToSign));
        String authorization = ALGORITHM
                + " Credential=" + accessKeyId + "/" + scope
                + ", SignedHeaders=" + signedHeaders
                + ", Signature=" + signature;

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("x-amz-content-sha256", payloadHash)
                .header("x-amz-date", amzDate)
                .header("Authorization", authorization);
        if (contentType != null && !contentType.isBlank()) {
            builder.header("Content-Type", contentType.trim());
        }
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofByteArray(body));
        }
        return builder.build();
    }

    private HttpResponse<byte[]> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException exception) {
            throw new StorageException("Erreur reseau vers R2", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new StorageException("Requete R2 interrompue", exception);
        }
    }

    private static String require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Configuration R2 incomplete : " + name + " est manquant");
        }
        return value.trim();
    }

    private static String encodeKey(String key) {
        String[] segments = key.split("/", -1);
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                encoded.append('/');
            }
            encoded.append(encode(segments[i]));
        }
        return encoded.toString();
    }

    private static String encode(String value) {
        StringBuilder encoded = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '.' || c == '_' || c == '~') {
                encoded.append((char) c);
            } else {
                encoded.append('%').append(String.format("%02X", c));
            }
        }
        return encoded.toString();
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponible", exception);
        }
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 indisponible", exception);
        }
    }
}
