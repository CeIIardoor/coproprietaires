package ma.copro.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.copro.common.Names;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/finances")
@PreAuthorize("hasRole('SYNDIC')")
public class FinanceController {

    private static final Set<String> TYPES_APPEL = Set.of("CHARGES_COURANTES", "TRAVAUX", "FONDS_RESERVE");
    private static final Set<String> MODES_PAIEMENT = Set.of("VIREMENT", "ESPECES", "CHEQUE", "CARTE");
    private static final Set<String> CANAUX = Set.of("EMAIL", "SMS");

    private final JdbcClient jdbc;
    private final RelanceNotifier relanceNotifier;

    public FinanceController(JdbcClient jdbc, RelanceNotifier relanceNotifier) {
        this.jdbc = jdbc;
        this.relanceNotifier = relanceNotifier;
    }

    @GetMapping("/summary")
    public Summary summary(@RequestParam(required = false) UUID immeubleId, @AuthenticationPrincipal Jwt jwt) {
        boolean f = true;
        String pid = jwt.getClaimAsString("immeuble");

        BigDecimal ouverture = scalar(
                "select coalesce(sum(solde_ouverture), 0) from immeuble" + (f ? " where id = cast(:id as uuid)" : ""),
                f ? Map.of("id", pid) : Map.of());
        BigDecimal entrees = scalar(
                "select coalesce(sum(p.montant), 0) from paiement p "
                        + "join appel_fonds_ligne l on l.id = p.ligne_id join appel_fonds a on a.id = l.appel_fonds_id"
                        + (f ? " where a.immeuble_id = cast(:id as uuid)" : ""),
                f ? Map.of("id", pid) : Map.of());
        BigDecimal sorties = scalar(
                "select coalesce(sum(d.montant), 0) from depense d" + (f ? " where d.immeuble_id = cast(:id as uuid)" : ""),
                f ? Map.of("id", pid) : Map.of());
        BigDecimal totalAppele = scalar(
                "select coalesce(sum(l.montant), 0) from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id "
                        + "where a.statut = 'EMIS'" + (f ? " and a.immeuble_id = cast(:id as uuid)" : ""),
                f ? Map.of("id", pid) : Map.of());
        BigDecimal creances = totalAppele.subtract(entrees).max(BigDecimal.ZERO);
        BigDecimal tresorerie = ouverture.add(entrees).subtract(sorties);
        int taux = totalAppele.signum() > 0
                ? entrees.multiply(BigDecimal.valueOf(100)).divide(totalAppele, 0, RoundingMode.HALF_UP).intValue()
                : 0;

        JdbcClient.StatementSpec spec = jdbc.sql(
                "select pb.libelle, sum(pb.montant_prevu) as prevu, "
                        + "coalesce(sum((select sum(d.montant) from depense d where d.poste_budget_id = pb.id)), 0) as realise "
                        + "from poste_budget pb join budget b on b.id = pb.budget_id"
                        + (f ? " where b.immeuble_id = cast(:id as uuid)" : "")
                        + " group by pb.libelle order by prevu desc");
        if (f) {
            spec = spec.param("id", pid);
        }
        List<PosteSummary> postes = spec.query((rs, n) -> new PosteSummary(
                rs.getString("libelle"), rs.getBigDecimal("prevu"), rs.getBigDecimal("realise"))).list();

        return new Summary(tresorerie, ouverture, entrees, sorties, creances, totalAppele, entrees, taux, postes);
    }

    @GetMapping("/appels-fonds")
    public List<AppelView> appels(@RequestParam(required = false) UUID immeubleId, @AuthenticationPrincipal Jwt jwt) {
        boolean f = true;
        String pid = jwt.getClaimAsString("immeuble");

        JdbcClient.StatementSpec spec = jdbc.sql(
                "select a.id, a.immeuble_id, i.nom as immeuble_nom, a.libelle, a.type, a.montant_total, "
                        + "a.date_emission, a.date_limite, a.statut "
                        + "from appel_fonds a join immeuble i on i.id = a.immeuble_id"
                        + (f ? " where a.immeuble_id = cast(:id as uuid)" : "")
                        + " order by a.date_limite desc, a.libelle");
        if (f) {
            spec = spec.param("id", pid);
        }
        List<AppelRow> rows = spec.query((rs, n) -> new AppelRow(
                rs.getObject("id", UUID.class),
                rs.getObject("immeuble_id", UUID.class),
                rs.getString("immeuble_nom"),
                rs.getString("libelle"),
                rs.getString("type"),
                rs.getBigDecimal("montant_total"),
                rs.getObject("date_emission", LocalDate.class),
                rs.getObject("date_limite", LocalDate.class),
                rs.getString("statut"))).list();

        Map<UUID, LocalDate> limites = new HashMap<>();
        for (AppelRow row : rows) {
            limites.put(row.id(), row.dateLimite());
        }

        JdbcClient.StatementSpec lineSpec = jdbc.sql(
                "select l.id, l.appel_fonds_id, l.lot_id, lot.numero as lot_numero, lot.tantiemes, "
                        + "c.prenom, c.nom, c.email, c.telephone, l.montant, "
                        + "coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0) as paye, "
                        + "coalesce((select max(r.niveau) from relance r where r.ligne_id = l.id), 0) as niveau_relance, "
                        + "(select count(*) from paiement p where p.ligne_id = l.id) as nb_paiements "
                        + "from appel_fonds_ligne l join lot on lot.id = l.lot_id join appel_fonds a on a.id = l.appel_fonds_id "
                        + "left join proprietaire_lot pl on pl.lot_id = l.lot_id and (pl.date_fin is null or pl.date_fin >= current_date) "
                        + "left join coproprietaire c on c.id = pl.coproprietaire_id"
                        + (f ? " where a.immeuble_id = cast(:id as uuid)" : "")
                        + " order by lot.numero");
        if (f) {
            lineSpec = lineSpec.param("id", pid);
        }
        LocalDate today = LocalDate.now();
        Map<UUID, List<LigneView>> lignesParAppel = new LinkedHashMap<>();
        lineSpec.query((rs, n) -> {
            UUID appelId = rs.getObject("appel_fonds_id", UUID.class);
            LocalDate limite = limites.get(appelId);
            if (limite == null) {
                return null;
            }
            BigDecimal montant = rs.getBigDecimal("montant");
            BigDecimal paye = rs.getBigDecimal("paye");
            BigDecimal reste = montant.subtract(paye);
            boolean retard = reste.signum() > 0 && limite.isBefore(today);
            long joursRetard = retard ? ChronoUnit.DAYS.between(limite, today) : 0;
            LigneView ligne = new LigneView(
                    rs.getObject("id", UUID.class),
                    rs.getObject("lot_id", UUID.class),
                    rs.getString("lot_numero"),
                    rs.getInt("tantiemes"),
                    Names.full(rs.getString("prenom"), rs.getString("nom")),
                    rs.getString("email"),
                    rs.getString("telephone"),
                    montant,
                    paye,
                    reste,
                    statutLigne(montant, paye, limite, today),
                    joursRetard,
                    rs.getInt("niveau_relance"),
                    rs.getInt("nb_paiements"));
            lignesParAppel.computeIfAbsent(appelId, key -> new ArrayList<>()).add(ligne);
            return null;
        }).list();

        List<AppelView> result = new ArrayList<>();
        for (AppelRow row : rows) {
            List<LigneView> lignes = lignesParAppel.getOrDefault(row.id(), List.of());
            BigDecimal encaisse = lignes.stream().map(LigneView::paye).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal reste = row.montantTotal().subtract(encaisse);
            result.add(new AppelView(row.id(), row.immeubleId(), row.immeubleNom(), row.libelle(), row.type(),
                    row.montantTotal(), row.dateEmission(), row.dateLimite(), row.statut(), encaisse, reste, lignes));
        }
        return result;
    }

    @PostMapping("/appels-fonds/{appelId}/lignes/{ligneId}/paiements")
    public ResponseEntity<?> encaisser(@PathVariable UUID appelId, @PathVariable UUID ligneId,
                                       @Valid @RequestBody PaiementRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        if (!MODES_PAIEMENT.contains(request.mode())) {
            return bad("Mode de paiement invalide");
        }
        LigneSolde ligne = jdbc.sql("select l.montant,"
                        + " coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0) as paye,"
                        + " a.date_limite"
                        + " from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id"
                        + " where l.id = cast(:ligneId as uuid) and l.appel_fonds_id = cast(:appelId as uuid)"
                        + " and a.immeuble_id = cast(:immeuble as uuid)")
                .param("ligneId", ligneId.toString())
                .param("appelId", appelId.toString())
                .param("immeuble", jwt.getClaimAsString("immeuble"))
                .query((rs, n) -> new LigneSolde(rs.getBigDecimal("montant"), rs.getBigDecimal("paye"),
                        rs.getObject("date_limite", LocalDate.class)))
                .optional().orElse(null);
        if (ligne == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ligne d'appel de fonds introuvable"));
        }
        BigDecimal reste = ligne.montant().subtract(ligne.paye());
        if (reste.signum() <= 0) {
            return bad("Cette ligne est deja soldee");
        }
        if (request.montant().compareTo(reste) > 0) {
            return bad("Le montant depasse le reste du (" + reste.setScale(2, RoundingMode.HALF_UP) + " MAD)");
        }
        UUID paiementId = UUID.randomUUID();
        jdbc.sql("insert into paiement (id, ligne_id, montant, date_paiement, mode, reference)"
                        + " values (cast(:id as uuid), cast(:ligneId as uuid), :montant, current_date, :mode, :reference)")
                .param("id", paiementId.toString())
                .param("ligneId", ligneId.toString())
                .param("montant", request.montant())
                .param("mode", request.mode())
                .param("reference", request.reference() == null || request.reference().isBlank() ? null : request.reference().trim())
                .update();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", paiementId, "montant", request.montant()));
    }

    @PostMapping("/appels-fonds/{appelId}/lignes/{ligneId}/relances")
    public ResponseEntity<?> relancer(@PathVariable UUID appelId, @PathVariable UUID ligneId,
                                      @Valid @RequestBody RelanceRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        if (!CANAUX.contains(request.canal())) {
            return bad("Canal de relance invalide");
        }
        LigneSolde ligne = jdbc.sql("select l.montant,"
                        + " coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0) as paye,"
                        + " a.date_limite"
                        + " from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id"
                        + " where l.id = cast(:ligneId as uuid) and l.appel_fonds_id = cast(:appelId as uuid)"
                        + " and a.immeuble_id = cast(:immeuble as uuid)")
                .param("ligneId", ligneId.toString())
                .param("appelId", appelId.toString())
                .param("immeuble", jwt.getClaimAsString("immeuble"))
                .query((rs, n) -> new LigneSolde(rs.getBigDecimal("montant"), rs.getBigDecimal("paye"),
                        rs.getObject("date_limite", LocalDate.class)))
                .optional().orElse(null);
        if (ligne == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ligne d'appel de fonds introuvable"));
        }
        if (ligne.montant().subtract(ligne.paye()).signum() <= 0) {
            return bad("Cette ligne est deja soldee");
        }
        int niveauActuel = jdbc.sql("select coalesce(max(niveau), 0) from relance where ligne_id = cast(:ligneId as uuid)")
                .param("ligneId", ligneId.toString())
                .query(Integer.class).single();
        if (niveauActuel >= 3) {
            return bad("Niveau maximal de relance atteint");
        }
        int niveau = niveauActuel + 1;
        UUID relanceId = UUID.randomUUID();
        jdbc.sql("insert into relance (id, ligne_id, niveau, canal) values (cast(:id as uuid), cast(:ligneId as uuid), :niveau, :canal)")
                .param("id", relanceId.toString())
                .param("ligneId", ligneId.toString())
                .param("niveau", niveau)
                .param("canal", request.canal())
                .update();
        RelanceNotifier.EnvoiResult envoi = relanceNotifier.envoyer(relanceId, ligneId, niveau, request.canal());
        return ResponseEntity.status(HttpStatus.CREATED).body(new RelanceResponse(niveau, envoi.canal(), envoi.statut(),
                envoi.destinataire(), envoi.fournisseur(), envoi.fournisseurMessageId(), envoi.erreur()));
    }

    @GetMapping("/journal-envois")
    public List<JournalEnvoiView> journalEnvois(@RequestParam(required = false) UUID immeubleId,
                                                @AuthenticationPrincipal Jwt jwt) {
        boolean f = true;
        String pid = jwt.getClaimAsString("immeuble");
        JdbcClient.StatementSpec spec = jdbc.sql("""
                select e.id, e.relance_id, r.niveau, e.canal, e.fournisseur, e.destinataire, e.sujet, e.contenu,
                       e.statut, e.fournisseur_message_id, e.erreur, e.created_at,
                       (select nullif(trim(concat_ws(' ', c2.prenom, c2.nom)), '')
                        from proprietaire_lot pl2 join coproprietaire c2 on c2.id = pl2.coproprietaire_id
                        where pl2.lot_id = l.lot_id and (pl2.date_fin is null or pl2.date_fin >= current_date)
                        order by pl2.date_debut desc limit 1) as coproprietaire_nom,
                       lot.numero as lot_numero, i.nom as immeuble_nom, a.libelle as appel_libelle
                from relance_envoi e
                join relance r on r.id = e.relance_id
                join appel_fonds_ligne l on l.id = r.ligne_id
                join appel_fonds a on a.id = l.appel_fonds_id
                join immeuble i on i.id = a.immeuble_id
                join lot on lot.id = l.lot_id
                """ + (f ? " where a.immeuble_id = cast(:id as uuid)" : "") + " order by e.created_at desc limit 100");
        if (f) {
            spec = spec.param("id", pid);
        }
        return spec.query((rs, n) -> {
            OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
            return new JournalEnvoiView(
                    rs.getObject("id", UUID.class),
                    rs.getObject("relance_id", UUID.class),
                    rs.getInt("niveau"),
                    rs.getString("canal"),
                    rs.getString("fournisseur"),
                    rs.getString("destinataire"),
                    rs.getString("sujet"),
                    rs.getString("contenu"),
                    rs.getString("statut"),
                    rs.getString("fournisseur_message_id"),
                    rs.getString("erreur"),
                    created == null ? null : created.toInstant(),
                    rs.getString("coproprietaire_nom"),
                    rs.getString("lot_numero"),
                    rs.getString("immeuble_nom"),
                    rs.getString("appel_libelle"));
        }).list();
    }

    @PostMapping("/appels-fonds")
    public ResponseEntity<?> creerAppel(@Valid @RequestBody NouvelAppelRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        if (!TYPES_APPEL.contains(request.type())) {
            return bad("Type d'appel invalide");
        }
        if (!request.immeubleId().toString().equals(jwt.getClaimAsString("immeuble"))) {
            return bad("Immeuble introuvable");
        }
        if (request.dateLimite().isBefore(LocalDate.now())) {
            return bad("La date limite doit etre aujourd'hui ou plus tard");
        }
        long immeubles = jdbc.sql("select count(*) from immeuble where id = cast(:id as uuid)")
                .param("id", request.immeubleId().toString()).query(Long.class).single();
        if (immeubles == 0) {
            return bad("Immeuble introuvable");
        }
        List<LotTantiemes> lots = jdbc.sql("select id, tantiemes from lot where immeuble_id = cast(:id as uuid) order by numero")
                .param("id", request.immeubleId().toString())
                .query((rs, n) -> new LotTantiemes(rs.getObject("id", UUID.class), rs.getInt("tantiemes")))
                .list();
        if (lots.isEmpty()) {
            return bad("Aucun lot dans cet immeuble");
        }
        int totalTantiemes = lots.stream().mapToInt(LotTantiemes::tantiemes).sum();
        UUID appelId = UUID.randomUUID();
        jdbc.sql("insert into appel_fonds (id, immeuble_id, libelle, type, montant_total, date_emission, date_limite, statut)"
                        + " values (cast(:id as uuid), cast(:immeubleId as uuid), :libelle, :type, :montantTotal, current_date, :dateLimite, 'EMIS')")
                .param("id", appelId.toString())
                .param("immeubleId", request.immeubleId().toString())
                .param("libelle", request.libelle().trim())
                .param("type", request.type())
                .param("montantTotal", request.montantTotal())
                .param("dateLimite", request.dateLimite())
                .update();
        BigDecimal cumul = BigDecimal.ZERO;
        for (int i = 0; i < lots.size(); i++) {
            LotTantiemes lot = lots.get(i);
            BigDecimal montantLigne = i == lots.size() - 1
                    ? request.montantTotal().subtract(cumul)
                    : request.montantTotal().multiply(BigDecimal.valueOf(lot.tantiemes()))
                            .divide(BigDecimal.valueOf(totalTantiemes), 2, RoundingMode.HALF_UP);
            cumul = cumul.add(montantLigne);
            jdbc.sql("insert into appel_fonds_ligne (id, appel_fonds_id, lot_id, montant)"
                            + " values (cast(:id as uuid), cast(:appelId as uuid), cast(:lotId as uuid), :montant)")
                    .param("id", UUID.randomUUID().toString())
                    .param("appelId", appelId.toString())
                    .param("lotId", lot.id().toString())
                    .param("montant", montantLigne)
                    .update();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", appelId));
    }

    static String statutLigne(BigDecimal montant, BigDecimal paye, LocalDate limite, LocalDate today) {
        BigDecimal reste = montant.subtract(paye);
        if (reste.signum() <= 0) {
            return "PAYE";
        }
        boolean retard = limite.isBefore(today);
        if (paye.signum() > 0) {
            return retard ? "PARTIEL_EN_RETARD" : "PARTIEL";
        }
        if (!retard) {
            return "A_VENIR";
        }
        return ChronoUnit.DAYS.between(limite, today) > 60 ? "IMPAYE" : "EN_RETARD";
    }

    private BigDecimal scalar(String sql, Map<String, Object> params) {
        JdbcClient.StatementSpec spec = jdbc.sql(sql);
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            spec = spec.param(entry.getKey(), entry.getValue());
        }
        BigDecimal value = spec.query(BigDecimal.class).single();
        return value == null ? BigDecimal.ZERO : value;
    }

    private static ResponseEntity<Map<String, Object>> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    public record Summary(BigDecimal tresorerie, BigDecimal soldeOuverture, BigDecimal entrees, BigDecimal sorties,
                          BigDecimal creances, BigDecimal totalAppele, BigDecimal totalEncaisse, int tauxRecouvrement,
                          List<PosteSummary> postes) {
    }

    public record PosteSummary(String libelle, BigDecimal prevu, BigDecimal realise) {
    }

    public record LigneView(UUID id, UUID lotId, String lotNumero, int tantiemes, String coproprietaireNom,
                            String coproprietaireEmail, String coproprietaireTelephone, BigDecimal montant,
                            BigDecimal paye, BigDecimal reste, String statut, long joursRetard, int niveauRelance,
                            int nbPaiements) {
    }

    public record RelanceResponse(int niveau, String canal, String statut, String destinataire, String fournisseur,
                                  String fournisseurMessageId, String erreur) {
    }

    public record JournalEnvoiView(UUID id, UUID relanceId, int niveau, String canal, String fournisseur,
                                   String destinataire, String sujet, String contenu, String statut,
                                   String fournisseurMessageId, String erreur, Instant dateEnvoi,
                                   String coproprietaireNom, String lotNumero, String immeubleNom,
                                   String appelLibelle) {
    }

    public record AppelView(UUID id, UUID immeubleId, String immeubleNom, String libelle, String type,
                            BigDecimal montantTotal, LocalDate dateEmission, LocalDate dateLimite, String statut,
                            BigDecimal encaisse, BigDecimal reste, List<LigneView> lignes) {
    }

    public record PaiementRequest(
            @NotNull(message = "Le montant est obligatoire")
            @DecimalMin(value = "0.01", message = "Le montant doit etre positif") BigDecimal montant,
            @NotBlank(message = "Le mode de paiement est obligatoire") String mode,
            String reference) {
    }

    public record RelanceRequest(@NotBlank(message = "Le canal est obligatoire") String canal) {
    }

    public record NouvelAppelRequest(
            @NotNull(message = "L'immeuble est obligatoire") UUID immeubleId,
            @NotBlank(message = "Le libelle est obligatoire") String libelle,
            @NotBlank(message = "Le type est obligatoire") String type,
            @NotNull(message = "Le montant est obligatoire")
            @DecimalMin(value = "0.01", message = "Le montant doit etre positif") BigDecimal montantTotal,
            @NotNull(message = "La date limite est obligatoire") LocalDate dateLimite) {
    }

    private record AppelRow(UUID id, UUID immeubleId, String immeubleNom, String libelle, String type,
                            BigDecimal montantTotal, LocalDate dateEmission, LocalDate dateLimite, String statut) {
    }

    private record LigneSolde(BigDecimal montant, BigDecimal paye, LocalDate dateLimite) {
    }

    private record LotTantiemes(UUID id, int tantiemes) {
    }
}
