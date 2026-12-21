package ma.copro.tenant;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Lit l'immeuble depuis le sous-domaine de la requete.
 * Le sous-domaine "admin" est reserve a l'administration (pas un immeuble).
 */
@Service
public class TenantService {

    public static final String ADMIN_SLUG = "admin";

    private final JdbcClient jdbc;
    private final TenantProperties properties;

    public TenantService(JdbcClient jdbc, TenantProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /** Domaine principal (apex), sous-domaine admin ou sous-domaine d'immeuble, sans le port. */
    public HostTenant parseHost(HttpServletRequest request) {
        String host = request.getHeader("Host");
        if (!StringUtils.hasText(host)) {
            host = request.getServerName();
        }
        if (!StringUtils.hasText(host)) {
            return new HostTenant(false, false, null);
        }
        host = host.trim().toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        if (colon >= 0) {
            host = host.substring(0, colon);
        }
        String base = properties.baseDomain() == null ? "" : properties.baseDomain().trim().toLowerCase(Locale.ROOT);
        if (base.isEmpty()) {
            return new HostTenant(false, false, null);
        }
        if (host.equals(base)) {
            return new HostTenant(true, false, null);
        }
        if (host.endsWith("." + base)) {
            String prefix = host.substring(0, host.length() - base.length() - 1);
            if (!prefix.isEmpty() && !prefix.contains(".")) {
                if (ADMIN_SLUG.equals(prefix)) {
                    return new HostTenant(false, true, null);
                }
                return new HostTenant(false, false, prefix);
            }
        }
        return new HostTenant(false, false, null);
    }

    public Optional<TenantBuilding> findBuilding(String slug) {
        if (!StringUtils.hasText(slug)) {
            return Optional.empty();
        }
        return jdbc.sql("select id, slug, nom, adresse, ville from immeuble where slug = :slug")
                .param("slug", slug)
                .query((rs, n) -> new TenantBuilding(
                        rs.getObject("id", UUID.class),
                        rs.getString("slug"),
                        rs.getString("nom"),
                        rs.getString("adresse"),
                        rs.getString("ville")))
                .optional();
    }

    /** Immeuble du sous-domaine ; vide pour le domaine principal, admin ou un sous-domaine inconnu. */
    public Optional<TenantBuilding> resolve(HttpServletRequest request) {
        HostTenant host = parseHost(request);
        if (host.apex() || host.admin()) {
            return Optional.empty();
        }
        return findBuilding(host.slug());
    }

    public record HostTenant(boolean apex, boolean admin, String slug) {
    }

    public record TenantBuilding(UUID id, String slug, String nom, String adresse, String ville) {
    }
}
