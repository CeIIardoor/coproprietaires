package ma.copro.tenant;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import ma.copro.config.SeedProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes publiques : immeuble du sous-domaine et liste des immeubles du domaine principal.
 */
@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final TenantService tenantService;
    private final JdbcClient jdbc;
    private final SeedProperties seedProperties;

    public PublicController(TenantService tenantService, JdbcClient jdbc, SeedProperties seedProperties) {
        this.tenantService = tenantService;
        this.jdbc = jdbc;
        this.seedProperties = seedProperties;
    }

    @GetMapping("/tenant")
    public ResponseEntity<?> tenant(HttpServletRequest request) {
        TenantService.HostTenant host = tenantService.parseHost(request);
        if (host.apex()) {
            return ResponseEntity.ok(new TenantView(true, null, null, null, null, null, List.of(), null));
        }
        TenantService.TenantBuilding building = tenantService.findBuilding(host.slug()).orElse(null);
        if (building == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Immeuble introuvable"));
        }
        List<String> demoAccounts = seedProperties.enabled()
                ? jdbc.sql("select email from app_user where immeuble_id = cast(:id as uuid) and enabled = true "
                        + "and lower(email) like '%@demo.ma' "
                        + "order by case role when 'SYNDIC' then 0 when 'COPROPRIETAIRE' then 1 else 2 end, email")
                        .param("id", building.id().toString())
                        .query(String.class)
                        .list()
                : List.of();
        String demoPassword = seedProperties.enabled() && seedProperties.password() != null
                && !seedProperties.password().isBlank() ? seedProperties.password() : null;
        return ResponseEntity.ok(new TenantView(false, building.id(), building.slug(), building.nom(),
                building.adresse(), building.ville(), demoAccounts, demoPassword));
    }

    @GetMapping("/immeubles")
    public List<ImmeublePublicView> immeubles() {
        return jdbc.sql("select slug, nom, ville from immeuble order by nom")
                .query((rs, n) -> new ImmeublePublicView(rs.getString("slug"), rs.getString("nom"),
                        rs.getString("ville")))
                .list();
    }

    public record TenantView(boolean apex, UUID id, String slug, String nom, String adresse, String ville,
                             List<String> demoAccounts, String demoPassword) {
    }

    public record ImmeublePublicView(String slug, String nom, String ville) {
    }
}
