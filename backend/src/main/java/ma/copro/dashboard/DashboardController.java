package ma.copro.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import ma.copro.user.Role;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private static final String CREANCES_SQL = """
            select coalesce(sum(l.montant - coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)), 0)
            from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id
            where a.statut = 'EMIS'
            """;

    private final JdbcClient jdbc;

    public DashboardController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public DashboardResponse dashboard(@AuthenticationPrincipal Jwt jwt) {
        Role role = Role.valueOf(jwt.getClaimAsString("role"));
        String uid = jwt.getClaimAsString("uid");
        Map<String, Long> stats = switch (role) {
            case SYNDIC -> syndicStats();
            case COPROPRIETAIRE -> coproprietaireStats(uid, jwt.getSubject());
            case PRESTATAIRE -> prestataireStats(uid);
        };
        return new DashboardResponse(role, jwt.getClaimAsString("name"), stats);
    }

    private Map<String, Long> syndicStats() {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("immeubles", count("select count(*) from immeuble"));
        stats.put("lots", count("select count(*) from lot"));
        stats.put("coproprietaires", count("select count(*) from coproprietaire"));
        BigDecimal creances = decimal(CREANCES_SQL);
        stats.put("creances", creances.longValue());
        BigDecimal tresorerie = decimal("""
                select coalesce((select sum(solde_ouverture) from immeuble), 0)
                     + coalesce((select sum(p.montant) from paiement p), 0)
                     - coalesce((select sum(d.montant) from depense d), 0)
                """);
        stats.put("tresorerie", tresorerie.longValue());
        BigDecimal appele = decimal("""
                select coalesce(sum(l.montant), 0) from appel_fonds_ligne l
                join appel_fonds a on a.id = l.appel_fonds_id where a.statut = 'EMIS'
                """);
        BigDecimal encaisse = decimal("""
                select coalesce(sum(p.montant), 0) from paiement p
                join appel_fonds_ligne l on l.id = p.ligne_id
                join appel_fonds a on a.id = l.appel_fonds_id where a.statut = 'EMIS'
                """);
        stats.put("tauxRecouvrement", appele.signum() > 0
                ? encaisse.multiply(BigDecimal.valueOf(100)).divide(appele, 0, RoundingMode.HALF_UP).longValue()
                : 0L);
        stats.put("ticketsOuverts", count("select count(*) from ticket where statut <> 'RESOLU'"));
        stats.put("ticketsUrgents", count("select count(*) from ticket where statut <> 'RESOLU' and priorite = 'URGENTE'"));
        stats.put("lignesEnRetard", count("""
                select count(*) from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id
                where a.statut = 'EMIS' and a.date_limite < current_date
                  and l.montant > coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)
                """));
        return stats;
    }

    private Map<String, Long> coproprietaireStats(String uid, String email) {
        Map<String, Long> stats = new LinkedHashMap<>();
        UUID coproId = jdbc.sql("""
                        select id from coproprietaire
                        where user_id = cast(:uid as uuid) or lower(email) = lower(:email)
                        order by (user_id is not null) desc
                        limit 1
                        """)
                .param("uid", uid)
                .param("email", email)
                .query((rs, n) -> rs.getObject("id", UUID.class))
                .optional().orElse(null);
        if (coproId == null) {
            stats.put("lots", 0L);
            stats.put("immeubles", 0L);
            stats.put("soldeDu", 0L);
            stats.put("ticketsOuverts", count("select count(*) from ticket where cree_par = cast(:uid as uuid) and statut <> 'RESOLU'", "uid", uid));
            return stats;
        }
        String id = coproId.toString();
        stats.put("lots", count("""
                select count(*) from proprietaire_lot
                where coproprietaire_id = cast(:id as uuid) and (date_fin is null or date_fin >= current_date)
                """, "id", id));
        stats.put("immeubles", count("""
                select count(distinct lt.immeuble_id) from lot lt
                join proprietaire_lot pl on pl.lot_id = lt.id
                where pl.coproprietaire_id = cast(:id as uuid) and (pl.date_fin is null or pl.date_fin >= current_date)
                """, "id", id));
        BigDecimal solde = jdbc.sql("""
                        select coalesce(sum(l.montant - coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)), 0)
                        from appel_fonds_ligne l
                        join appel_fonds a on a.id = l.appel_fonds_id
                        join proprietaire_lot pl on pl.lot_id = l.lot_id and (pl.date_fin is null or pl.date_fin >= current_date)
                        where pl.coproprietaire_id = cast(:id as uuid) and a.statut = 'EMIS'
                        """)
                .param("id", id).query(BigDecimal.class).single();
        stats.put("soldeDu", (solde == null ? BigDecimal.ZERO : solde).longValue());
        stats.put("ticketsOuverts", count("select count(*) from ticket where cree_par = cast(:uid as uuid) and statut <> 'RESOLU'", "uid", uid));
        return stats;
    }

    private Map<String, Long> prestataireStats(String uid) {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("ticketsAssignes", count("select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut <> 'RESOLU'", "uid", uid));
        stats.put("enCours", count("select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'EN_COURS'", "uid", uid));
        stats.put("enAttente", count("select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'ATTENTE_FOURNISSEUR'", "uid", uid));
        stats.put("urgents", count("select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut <> 'RESOLU' and priorite = 'URGENTE'", "uid", uid));
        stats.put("resolus", count("select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'RESOLU'", "uid", uid));
        return stats;
    }

    private long count(String sql, String... params) {
        JdbcClient.StatementSpec spec = jdbc.sql(sql);
        for (int i = 0; i + 1 < params.length; i += 2) {
            spec = spec.param(params[i], params[i + 1]);
        }
        Long value = spec.query(Long.class).single();
        return value == null ? 0L : value;
    }

    private BigDecimal decimal(String sql) {
        BigDecimal value = jdbc.sql(sql).query(BigDecimal.class).single();
        return value == null ? BigDecimal.ZERO : value;
    }

    public record DashboardResponse(Role role, String name, Map<String, Long> stats) {
    }
}
