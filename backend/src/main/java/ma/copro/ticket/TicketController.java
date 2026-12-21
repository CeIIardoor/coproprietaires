package ma.copro.ticket;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private static final Set<String> CATEGORIES = Set.of("FUITE", "ASCENSEUR", "PROPRETE", "ELECTRICITE", "SERRURERIE", "TRAVAUX", "AUTRE");
    private static final Set<String> PRIORITES = Set.of("BASSE", "NORMALE", "HAUTE", "URGENTE");
    private static final Set<String> STATUTS = Set.of("A_TRAITER", "EN_COURS", "ATTENTE_FOURNISSEUR", "RESOLU");

    private static final String SELECT_BASE = """
            select t.id, t.titre, t.description, t.categorie, t.priorite, t.statut, t.date_creation, t.date_cloture,
                   t.immeuble_id, i.nom as immeuble_nom, lot.numero as lot_numero,
                   t.assigne_a, a.full_name as assigne_nom, cp.full_name as cree_par_nom,
                   (select count(*) from ticket_piece_jointe pj where pj.ticket_id = t.id) as nb_pieces,
                   (select count(*) from ticket_historique h where h.ticket_id = t.id) as nb_evenements
            from ticket t
            join immeuble i on i.id = t.immeuble_id
            left join lot on lot.id = t.lot_id
            left join app_user a on a.id = t.assigne_a
            left join app_user cp on cp.id = t.cree_par
            """;

    private static final RowMapper<TicketView> MAPPER = (rs, n) -> new TicketView(
            rs.getObject("id", UUID.class),
            rs.getString("titre"),
            rs.getString("description"),
            rs.getString("categorie"),
            rs.getString("priorite"),
            rs.getString("statut"),
            toInstant(rs.getObject("date_creation", OffsetDateTime.class)),
            toInstant(rs.getObject("date_cloture", OffsetDateTime.class)),
            rs.getObject("immeuble_id", UUID.class),
            rs.getString("immeuble_nom"),
            rs.getString("lot_numero"),
            rs.getObject("assigne_a", UUID.class),
            rs.getString("assigne_nom"),
            rs.getString("cree_par_nom"),
            rs.getInt("nb_pieces"),
            rs.getInt("nb_evenements"));

    private final JdbcClient jdbc;
    private final TicketPhotoService photoService;

    public TicketController(JdbcClient jdbc, TicketPhotoService photoService) {
        this.jdbc = jdbc;
        this.photoService = photoService;
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    @GetMapping
    public List<TicketView> list(@AuthenticationPrincipal Jwt jwt) {
        boolean onlyAssigned = "PRESTATAIRE".equals(jwt.getClaimAsString("role"));
        JdbcClient.StatementSpec spec = jdbc.sql(SELECT_BASE
                + " where t.immeuble_id = cast(:immeuble as uuid)"
                + (onlyAssigned ? " and t.assigne_a = cast(:userId as uuid)" : "")
                + " order by case t.priorite when 'URGENTE' then 0 when 'HAUTE' then 1 when 'NORMALE' then 2 else 3 end,"
                + " t.date_creation desc")
                .param("immeuble", jwt.getClaimAsString("immeuble"));
        if (onlyAssigned) {
            spec = spec.param("userId", jwt.getClaimAsString("uid"));
        }
        return spec.query(MAPPER).list();
    }

    @GetMapping("/prestataires")
    public List<PrestataireView> prestataires(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.sql("select id, full_name, email from app_user where role = 'PRESTATAIRE' and enabled = true "
                        + "and immeuble_id = cast(:immeuble as uuid) order by full_name")
                .param("immeuble", jwt.getClaimAsString("immeuble"))
                .query((rs, n) -> new PrestataireView(rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("email")))
                .list();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> detail(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        ResponseEntity<?> denied = checkAccess(id, jwt);
        if (denied != null) {
            return denied;
        }
        return detailResponse(id);
    }

    @PostMapping(value = "/{id}/pieces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> addPiece(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
                                      @AuthenticationPrincipal Jwt jwt) {
        ResponseEntity<?> denied = checkAccess(id, jwt);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(photoService.ajouter(id, file, jwt.getClaimAsString("uid")));
        } catch (TicketPhotoService.PhotoException exception) {
            return ResponseEntity.status(exception.status()).body(Map.of("error", exception.getMessage()));
        }
    }

    @GetMapping("/{id}/pieces/{pieceId}")
    public ResponseEntity<?> piece(@PathVariable UUID id, @PathVariable UUID pieceId,
                                   @AuthenticationPrincipal Jwt jwt) {
        ResponseEntity<?> denied = checkAccess(id, jwt);
        if (denied != null) {
            return denied;
        }
        return photoResponse(id, pieceId, false);
    }

    @GetMapping("/{id}/pieces/{pieceId}/thumbnail")
    public ResponseEntity<?> pieceThumbnail(@PathVariable UUID id, @PathVariable UUID pieceId,
                                            @AuthenticationPrincipal Jwt jwt) {
        ResponseEntity<?> denied = checkAccess(id, jwt);
        if (denied != null) {
            return denied;
        }
        return photoResponse(id, pieceId, true);
    }

    private ResponseEntity<?> checkAccess(UUID ticketId, Jwt jwt) {
        TicketState state = jdbc.sql("select statut, assigne_a, immeuble_id from ticket where id = cast(:id as uuid)")
                .param("id", ticketId.toString())
                .query((rs, n) -> new TicketState(rs.getString("statut"), rs.getObject("assigne_a", UUID.class),
                        rs.getObject("immeuble_id", UUID.class)))
                .optional().orElse(null);
        if (state == null || state.immeubleId() == null
                || !state.immeubleId().toString().equals(jwt.getClaimAsString("immeuble"))) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ticket introuvable"));
        }
        if ("PRESTATAIRE".equals(jwt.getClaimAsString("role"))
                && (state.assigneA() == null || !state.assigneA().toString().equals(jwt.getClaimAsString("uid")))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Ce ticket ne vous est pas assigne"));
        }
        return null;
    }

    private ResponseEntity<?> photoResponse(UUID ticketId, UUID pieceId, boolean miniature) {
        return photoService.charger(ticketId, pieceId, miniature)
                .<ResponseEntity<?>>map(piece -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(piece.contentType() == null
                                ? MediaType.IMAGE_JPEG_VALUE : piece.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(piece.bytes()))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Piece jointe introuvable")));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SYNDIC','COPROPRIETAIRE')")
    public ResponseEntity<?> create(@Valid @RequestBody CreateTicketRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (!CATEGORIES.contains(request.categorie())) {
            return bad("Categorie invalide");
        }
        if (!PRIORITES.contains(request.priorite())) {
            return bad("Priorite invalide");
        }
        if (!request.immeubleId().toString().equals(jwt.getClaimAsString("immeuble"))) {
            return bad("Immeuble introuvable");
        }
        long immeubles = jdbc.sql("select count(*) from immeuble where id = cast(:id as uuid)")
                .param("id", request.immeubleId().toString()).query(Long.class).single();
        if (immeubles == 0) {
            return bad("Immeuble introuvable");
        }
        if (request.lotId() != null) {
            long lots = jdbc.sql("select count(*) from lot where id = cast(:lotId as uuid) and immeuble_id = cast(:immeubleId as uuid)")
                    .param("lotId", request.lotId().toString())
                    .param("immeubleId", request.immeubleId().toString())
                    .query(Long.class).single();
            if (lots == 0) {
                return bad("Le lot n'appartient pas a cet immeuble");
            }
        }
        UUID ticketId = UUID.randomUUID();
        if (request.lotId() == null) {
            jdbc.sql("insert into ticket (id, immeuble_id, titre, description, categorie, priorite, statut, cree_par)"
                            + " values (cast(:id as uuid), cast(:immeubleId as uuid), :titre, :description, :categorie, :priorite, 'A_TRAITER', cast(:creePar as uuid))")
                    .param("id", ticketId.toString())
                    .param("immeubleId", request.immeubleId().toString())
                    .param("titre", request.titre().trim())
                    .param("description", request.description() == null ? null : request.description().trim())
                    .param("categorie", request.categorie())
                    .param("priorite", request.priorite())
                    .param("creePar", jwt.getClaimAsString("uid"))
                    .update();
        } else {
            jdbc.sql("insert into ticket (id, immeuble_id, lot_id, titre, description, categorie, priorite, statut, cree_par)"
                            + " values (cast(:id as uuid), cast(:immeubleId as uuid), cast(:lotId as uuid), :titre, :description, :categorie, :priorite, 'A_TRAITER', cast(:creePar as uuid))")
                    .param("id", ticketId.toString())
                    .param("immeubleId", request.immeubleId().toString())
                    .param("lotId", request.lotId().toString())
                    .param("titre", request.titre().trim())
                    .param("description", request.description() == null ? null : request.description().trim())
                    .param("categorie", request.categorie())
                    .param("priorite", request.priorite())
                    .param("creePar", jwt.getClaimAsString("uid"))
                    .update();
        }
        jdbc.sql("insert into ticket_historique (id, ticket_id, nouveau_statut, commentaire, auteur_id)"
                        + " values (cast(:id as uuid), cast(:ticketId as uuid), 'A_TRAITER', :commentaire, cast(:auteur as uuid))")
                .param("id", UUID.randomUUID().toString())
                .param("ticketId", ticketId.toString())
                .param("commentaire", "Creation du ticket")
                .param("auteur", jwt.getClaimAsString("uid"))
                .update();
        return detailResponse(ticketId);
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('SYNDIC','PRESTATAIRE')")
    public ResponseEntity<?> changeStatut(@PathVariable UUID id, @Valid @RequestBody StatutRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        if (!STATUTS.contains(request.statut())) {
            return bad("Statut invalide");
        }
        TicketState state = jdbc.sql("select statut, assigne_a, immeuble_id from ticket where id = cast(:id as uuid)")
                .param("id", id.toString())
                .query((rs, n) -> new TicketState(rs.getString("statut"), rs.getObject("assigne_a", UUID.class),
                        rs.getObject("immeuble_id", UUID.class)))
                .optional().orElse(null);
        if (state == null || state.immeubleId() == null
                || !state.immeubleId().toString().equals(jwt.getClaimAsString("immeuble"))) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ticket introuvable"));
        }
        ResponseEntity<?> denied = checkAccess(id, jwt);
        if (denied != null) {
            return denied;
        }
        if (state.statut().equals(request.statut())) {
            return detailResponse(id);
        }
        if ("RESOLU".equals(request.statut())) {
            jdbc.sql("update ticket set statut = :statut, date_cloture = now() where id = cast(:id as uuid)")
                    .param("statut", request.statut()).param("id", id.toString()).update();
        } else {
            jdbc.sql("update ticket set statut = :statut, date_cloture = null where id = cast(:id as uuid)")
                    .param("statut", request.statut()).param("id", id.toString()).update();
        }
        jdbc.sql("insert into ticket_historique (id, ticket_id, ancien_statut, nouveau_statut, auteur_id)"
                        + " values (cast(:id as uuid), cast(:ticketId as uuid), :ancien, :nouveau, cast(:auteur as uuid))")
                .param("id", UUID.randomUUID().toString())
                .param("ticketId", id.toString())
                .param("ancien", state.statut())
                .param("nouveau", request.statut())
                .param("auteur", jwt.getClaimAsString("uid"))
                .update();
        return detailResponse(id);
    }

    @PatchMapping("/{id}/assignation")
    @PreAuthorize("hasRole('SYNDIC')")
    public ResponseEntity<?> assign(@PathVariable UUID id, @RequestBody AssignationRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        TicketState state = jdbc.sql("select statut, assigne_a, immeuble_id from ticket where id = cast(:id as uuid)")
                .param("id", id.toString())
                .query((rs, n) -> new TicketState(rs.getString("statut"), rs.getObject("assigne_a", UUID.class),
                        rs.getObject("immeuble_id", UUID.class)))
                .optional().orElse(null);
        if (state == null || state.immeubleId() == null
                || !state.immeubleId().toString().equals(jwt.getClaimAsString("immeuble"))) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ticket introuvable"));
        }
        String commentaire;
        if (request.assigneA() == null) {
            jdbc.sql("update ticket set assigne_a = null where id = cast(:id as uuid)")
                    .param("id", id.toString()).update();
            commentaire = "Assignation retiree";
        } else {
            PrestataireView prestataire = jdbc.sql(
                            "select id, full_name, email from app_user where id = cast(:id as uuid) and role = 'PRESTATAIRE' "
                                    + "and immeuble_id = cast(:immeuble as uuid)")
                    .param("id", request.assigneA().toString())
                    .param("immeuble", jwt.getClaimAsString("immeuble"))
                    .query((rs, n) -> new PrestataireView(rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("email")))
                    .optional().orElse(null);
            if (prestataire == null) {
                return bad("Prestataire introuvable");
            }
            jdbc.sql("update ticket set assigne_a = cast(:assigne as uuid) where id = cast(:id as uuid)")
                    .param("assigne", prestataire.id().toString())
                    .param("id", id.toString()).update();
            commentaire = "Assigne a " + prestataire.fullName();
        }
        jdbc.sql("insert into ticket_historique (id, ticket_id, ancien_statut, nouveau_statut, commentaire, auteur_id)"
                        + " values (cast(:id as uuid), cast(:ticketId as uuid), :statut, :statut, :commentaire, cast(:auteur as uuid))")
                .param("id", UUID.randomUUID().toString())
                .param("ticketId", id.toString())
                .param("statut", state.statut())
                .param("commentaire", commentaire)
                .param("auteur", jwt.getClaimAsString("uid"))
                .update();
        return detailResponse(id);
    }

    private ResponseEntity<?> detailResponse(UUID id) {
        TicketView ticket = jdbc.sql(SELECT_BASE + " where t.id = cast(:id as uuid)")
                .param("id", id.toString())
                .query(MAPPER).optional().orElse(null);
        if (ticket == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ticket introuvable"));
        }
        List<HistoriqueView> historique = jdbc.sql(
                        "select h.id, h.ancien_statut, h.nouveau_statut, h.commentaire, h.date_creation, u.full_name as auteur_nom "
                                + "from ticket_historique h left join app_user u on u.id = h.auteur_id "
                                + "where h.ticket_id = cast(:id as uuid) order by h.date_creation asc")
                .param("id", id.toString())
                .query((rs, n) -> new HistoriqueView(
                        rs.getObject("id", UUID.class),
                        rs.getString("ancien_statut"),
                        rs.getString("nouveau_statut"),
                        rs.getString("commentaire"),
                        rs.getString("auteur_nom"),
                        toInstant(rs.getObject("date_creation", OffsetDateTime.class))))
                .list();
        List<PieceJointeView> pieces = jdbc.sql(
                        "select id, nom_fichier, url, thumbnail_key, content_type, taille_octets, largeur, hauteur "
                                + "from ticket_piece_jointe where ticket_id = cast(:id as uuid) order by created_at")
                .param("id", id.toString())
                .query((rs, n) -> {
                    String url = rs.getString("url");
                    String thumbnailKey = rs.getString("thumbnail_key");
                    String contentType = rs.getString("content_type");
                    Integer taille = rs.getObject("taille_octets", Integer.class);
                    Integer largeur = rs.getObject("largeur", Integer.class);
                    Integer hauteur = rs.getObject("hauteur", Integer.class);
                    return new PieceJointeView(
                            rs.getObject("id", UUID.class), rs.getString("nom_fichier"), url,
                            thumbnailKey == null ? null : url + "/thumbnail",
                            contentType == null || contentType.isBlank() ? null : contentType,
                            taille, largeur, hauteur);
                })
                .list();
        return ResponseEntity.ok(new TicketDetail(ticket, historique, pieces));
    }

    private static ResponseEntity<Map<String, Object>> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    public record TicketView(UUID id, String titre, String description, String categorie, String priorite, String statut,
                             Instant dateCreation, Instant dateCloture, UUID immeubleId, String immeubleNom,
                             String lotNumero, UUID assigneId, String assigneNom, String creeParNom, int nbPiecesJointes,
                             int nbEvenements) {
    }

    public record HistoriqueView(UUID id, String ancienStatut, String nouveauStatut, String commentaire,
                                 String auteurNom, Instant dateCreation) {
    }

    public record PieceJointeView(UUID id, String nomFichier, String url, String thumbnailUrl, String contentType,
                                  Integer tailleOctets, Integer largeur, Integer hauteur) {
    }

    public record PrestataireView(UUID id, String fullName, String email) {
    }

    public record TicketDetail(TicketView ticket, List<HistoriqueView> historique, List<PieceJointeView> piecesJointes) {
    }

    public record CreateTicketRequest(
            @NotNull(message = "L'immeuble est obligatoire") UUID immeubleId,
            UUID lotId,
            @NotBlank(message = "Le titre est obligatoire") String titre,
            String description,
            @NotBlank(message = "La categorie est obligatoire") String categorie,
            @NotBlank(message = "La priorite est obligatoire") String priorite) {
    }

    public record StatutRequest(@NotBlank(message = "Le statut est obligatoire") String statut) {
    }

    public record AssignationRequest(UUID assigneA) {
    }

    private record TicketState(String statut, UUID assigneA, UUID immeubleId) {
    }
}
