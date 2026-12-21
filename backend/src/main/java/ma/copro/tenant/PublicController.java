package ma.copro.tenant;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.copro.config.SeedProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes publiques : immeuble du sous-domaine, liste des immeubles du domaine principal
 * et demande d'abonnement depuis la page d'accueil.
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
            return ResponseEntity.ok(new TenantView(true, false, null, null, null, null, null, List.of(), null));
        }
        if (host.admin()) {
            return ResponseEntity.ok(new TenantView(false, true, null, null, null, null, null, List.of(), null));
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
        return ResponseEntity.ok(new TenantView(false, false, building.id(), building.slug(), building.nom(),
                building.adresse(), building.ville(), demoAccounts, demoPassword));
    }

    @GetMapping("/immeubles")
    public List<ImmeublePublicView> immeubles() {
        return jdbc.sql("select slug, nom, ville from immeuble order by nom")
                .query((rs, n) -> new ImmeublePublicView(rs.getString("slug"), rs.getString("nom"),
                        rs.getString("ville")))
                .list();
    }

    @PostMapping("/demandes")
    public ResponseEntity<?> demande(@Valid @RequestBody DemandeRequest request, HttpServletRequest httpRequest) {
        if (!tenantService.parseHost(httpRequest).apex()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ressource introuvable"));
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into demande_abonnement (id, agence, contact_nom, email, telephone, message)
                values (cast(:id as uuid), :agence, :contactNom, :email, nullif(:telephone, ''), nullif(:message, ''))
                """)
                .param("id", id.toString())
                .param("agence", request.agence().trim())
                .param("contactNom", request.contactNom().trim())
                .param("email", request.email().trim().toLowerCase(Locale.ROOT))
                .param("telephone", request.telephone() == null ? "" : request.telephone().trim())
                .param("message", request.message() == null ? "" : request.message().trim())
                .update();
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    public record TenantView(boolean apex, boolean admin, UUID id, String slug, String nom, String adresse,
                             String ville, List<String> demoAccounts, String demoPassword) {
    }

    public record ImmeublePublicView(String slug, String nom, String ville) {
    }

    public record DemandeRequest(
            @NotBlank(message = "Le nom de l'agence est obligatoire")
            @Size(max = 150, message = "150 caracteres maximum") String agence,
            @NotBlank(message = "Le nom du contact est obligatoire")
            @Size(max = 150, message = "150 caracteres maximum") String contactNom,
            @NotBlank(message = "L'email est obligatoire") @Email(message = "Email invalide")
            @Size(max = 255, message = "255 caracteres maximum") String email,
            @Size(max = 30, message = "30 caracteres maximum") String telephone,
            @Size(max = 2000, message = "2000 caracteres maximum") String message) {
    }
}
