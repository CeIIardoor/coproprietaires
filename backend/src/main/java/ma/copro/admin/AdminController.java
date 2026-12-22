package ma.copro.admin;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.copro.tenant.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administration de la plateforme (sous-domaine admin) : immeubles et demandes d'abonnement.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]([a-z0-9-]*[a-z0-9])?$");
    private static final Set<String> RESERVED_SLUGS = Set.of("admin", "www", "api");

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TenantService tenantService;
    private final CertificatService certificatService;

    public AdminController(JdbcClient jdbc, PasswordEncoder passwordEncoder, TenantService tenantService,
                           CertificatService certificatService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.tenantService = tenantService;
        this.certificatService = certificatService;
    }

    @GetMapping("/immeubles")
    public ResponseEntity<?> immeubles(HttpServletRequest request) {
        ResponseEntity<?> denied = requireAdminHost(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(jdbc.sql("""
                select i.id, i.nom, i.adresse, i.ville, i.slug, i.created_at,
                       (select count(*) from lot l where l.immeuble_id = i.id) as nb_lots,
                       (select string_agg(u.email, ', ' order by u.email) from app_user u
                         where u.immeuble_id = i.id and u.role = 'SYNDIC') as syndics
                from immeuble i
                order by i.created_at, i.nom
                """)
                .query((rs, n) -> new BuildingAdminView(
                        rs.getObject("id", UUID.class),
                        rs.getString("nom"),
                        rs.getString("adresse"),
                        rs.getString("ville"),
                        rs.getString("slug"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getInt("nb_lots"),
                        rs.getString("syndics")))
                .list());
    }

    @PostMapping("/immeubles")
    @Transactional
    public ResponseEntity<?> createImmeuble(@Valid @RequestBody CreateBuildingRequest body,
                                            HttpServletRequest request) {
        ResponseEntity<?> denied = requireAdminHost(request);
        if (denied != null) {
            return denied;
        }
        String slug = body.slug().trim().toLowerCase(Locale.ROOT);
        if (!SLUG.matcher(slug).matches()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Slug invalide : minuscules, chiffres et tirets seulement"));
        }
        if (RESERVED_SLUGS.contains(slug)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ce sous-domaine est reserve"));
        }
        boolean slugTaken = jdbc.sql("select exists(select 1 from immeuble where slug = :slug)")
                .param("slug", slug)
                .query(Boolean.class)
                .single();
        if (slugTaken) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Un immeuble utilise deja ce sous-domaine"));
        }
        String email = body.syndicEmail().trim().toLowerCase(Locale.ROOT);
        boolean emailTaken = jdbc.sql("select exists(select 1 from app_user where lower(email) = :email)")
                .param("email", email)
                .query(Boolean.class)
                .single();
        if (emailTaken) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Un compte existe deja avec cet email"));
        }
        UUID buildingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String nom = body.nom().trim();
        jdbc.sql("""
                insert into immeuble (id, nom, adresse, ville, slug, nb_lots, nb_tantiemes, solde_ouverture)
                values (cast(:id as uuid), :nom, :adresse, :ville, :slug, 0, 1000, 0)
                """)
                .param("id", buildingId.toString())
                .param("nom", nom)
                .param("adresse", body.adresse().trim())
                .param("ville", body.ville().trim())
                .param("slug", slug)
                .update();
        jdbc.sql("""
                insert into app_user (id, email, password_hash, full_name, phone, role, immeuble_id, enabled)
                values (cast(:id as uuid), :email, :hash, :fullName, nullif(:phone, ''), 'SYNDIC',
                        cast(:immeuble as uuid), true)
                """)
                .param("id", userId.toString())
                .param("email", email)
                .param("hash", passwordEncoder.encode(body.syndicPassword()))
                .param("fullName", body.syndicFullName().trim())
                .param("phone", body.syndicPhone() == null ? "" : body.syndicPhone().trim())
                .param("immeuble", buildingId.toString())
                .update();
        CertificatService.CertificatResult cert = certificatService.request(slug);
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedBuildingView(buildingId, nom, slug, email,
                "sudo scripts/add-building-cert.sh " + slug, cert.ok(), cert.message()));
    }

    @GetMapping("/demandes")
    public ResponseEntity<?> demandes(HttpServletRequest request) {
        ResponseEntity<?> denied = requireAdminHost(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(jdbc.sql("""
                select id, agence, contact_nom, email, telephone, message, statut, created_at
                from demande_abonnement
                order by created_at desc
                """)
                .query((rs, n) -> new DemandeAdminView(
                        rs.getObject("id", UUID.class),
                        rs.getString("agence"),
                        rs.getString("contact_nom"),
                        rs.getString("email"),
                        rs.getString("telephone"),
                        rs.getString("message"),
                        rs.getString("statut"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list());
    }

    @PostMapping("/demandes/{id}/traiter")
    public ResponseEntity<?> traiterDemande(@PathVariable UUID id, HttpServletRequest request) {
        ResponseEntity<?> denied = requireAdminHost(request);
        if (denied != null) {
            return denied;
        }
        jdbc.sql("update demande_abonnement set statut = 'TRAITEE' where id = cast(:id as uuid)")
                .param("id", id.toString())
                .update();
        return jdbc.sql("""
                select id, agence, contact_nom, email, telephone, message, statut, created_at
                from demande_abonnement where id = cast(:id as uuid)
                """)
                .param("id", id.toString())
                .query((rs, n) -> new DemandeAdminView(
                        rs.getObject("id", UUID.class),
                        rs.getString("agence"),
                        rs.getString("contact_nom"),
                        rs.getString("email"),
                        rs.getString("telephone"),
                        rs.getString("message"),
                        rs.getString("statut"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional()
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Demande introuvable")));
    }

    private ResponseEntity<?> requireAdminHost(HttpServletRequest request) {
        if (!tenantService.parseHost(request).admin()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ressource introuvable"));
        }
        return null;
    }

    public record BuildingAdminView(UUID id, String nom, String adresse, String ville, String slug,
                                    Instant createdAt, int nbLots, String syndics) {
    }

    public record CreateBuildingRequest(
            @NotBlank(message = "Le nom de l'immeuble est obligatoire")
            @Size(max = 150, message = "150 caracteres maximum") String nom,
            @NotBlank(message = "L'adresse est obligatoire")
            @Size(max = 255, message = "255 caracteres maximum") String adresse,
            @NotBlank(message = "La ville est obligatoire")
            @Size(max = 100, message = "100 caracteres maximum") String ville,
            @NotBlank(message = "Le slug est obligatoire")
            @Size(max = 63, message = "63 caracteres maximum") String slug,
            @NotBlank(message = "Le nom du syndic est obligatoire")
            @Size(max = 255, message = "255 caracteres maximum") String syndicFullName,
            @NotBlank(message = "L'email du syndic est obligatoire") @Email(message = "Email invalide")
            @Size(max = 255, message = "255 caracteres maximum") String syndicEmail,
            @Size(max = 30, message = "30 caracteres maximum") String syndicPhone,
            @NotBlank(message = "Le mot de passe du syndic est obligatoire")
            @Size(min = 8, message = "Le mot de passe doit contenir au moins 8 caracteres") String syndicPassword) {
    }

    public record CreatedBuildingView(UUID id, String nom, String slug, String syndicEmail, String certCommand,
                                      boolean certOk, String certMessage) {
    }

    public record DemandeAdminView(UUID id, String agence, String contactNom, String email, String telephone,
                                   String message, String statut, Instant createdAt) {
    }
}
