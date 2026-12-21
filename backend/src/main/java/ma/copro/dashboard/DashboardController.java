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

/**
 * Statistiques de l'immeuble du sous-domaine (claim "immeuble" du jeton).
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final JdbcClient jdbc;

    public DashboardController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public DashboardResponse dashboard(@AuthenticationPrincipal Jwt jwt) {
        Role role = Role.valueOf(jwt.getClaimAsString("role"));
        String uid = jwt.getClaimAsString("uid");
        String immeuble = jwt.getClaimAsString("immeuble");
        Map<String, Long> stats = switch (role) {
            case SYNDIC -> syndicStats(immeuble);
            case COPROPRIETAIRE -> coproprietaireStats(uid, jwt.getSubject(), immeuble);
            case PRESTATAIRE -> prestataireStats(uid, immeuble);
            case ADMIN -> Map.of();
        };
        return new DashboardResponse(role, jwt.getClaimAsString("name"), stats);
    }

    private Map<String, Long> syndicStats(String immeuble) {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("immeubles", count("select count(*) from immeuble where id = cast(:id as uuid)", "id", immeuble));
        stats.put("lots", count("select count(*) from lot where immeuble_id = cast(:id as uuid)", "id", immeuble));
        stats.put("coproprietaires", count("""
                select count(distinct pl.coproprietaire_id)
                from proprietaire_lot pl join lot l on l.id = pl.lot_id
                where l.immeuble_id = cast(:id as uuid) and (pl.date_fin is null or pl.date_fin >= current_date)
                """, "id", immeuble));
        BigDecimal creances = decimal("""
                select coalesce(sum(l.montant - coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)), 0)
                from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id
                where a.statut = 'EMIS' and a.immeuble_id = cast(:id as uuid)
                """, "id", immeuble);
        stats.put("creances", creances.longValue());
        BigDecimal tresorerie = decimal("""
                select coalesce((select sum(solde_ouverture) from immeuble where id = cast(:id as uuid)), 0)
                     + coalesce((select sum(p.montant) from paiement p
                                 join appel_fonds_ligne l on l.id = p.ligne_id
                                 join appel_fonds a on a.id = l.appel_fonds_id
                                 where a.immeuble_id = cast(:id as uuid)), 0)
                     - coalesce((select sum(d.montant) from depense d where d.immeuble_id = cast(:id as uuid)), 0)
                """, "id", immeuble);
        stats.put("tresorerie", tresorerie.longValue());
        BigDecimal appele = decimal("""
                select coalesce(sum(l.montant), 0) from appel_fonds_ligne l
                join appel_fonds a on a.id = l.appel_fonds_id
                where a.statut = 'EMIS' and a.immeuble_id = cast(:id as uuid)
                """, "id", immeuble);
        BigDecimal encaisse = decimal("""
                select coalesce(sum(p.montant), 0) from paiement p
                join appel_fonds_ligne l on l.id = p.ligne_id
                join appel_fonds a on a.id = l.appel_fonds_id
                where a.statut = 'EMIS' and a.immeuble_id = cast(:id as uuid)
                """, "id", immeuble);
        stats.put("tauxRecouvrement", appele.signum() > 0
                ? encaisse.multiply(BigDecimal.valueOf(100)).divide(appele, 0, RoundingMode.HALF_UP).longValue()
                : 0L);
        stats.put("ticketsOuverts", count(
                "select count(*) from ticket where statut <> 'RESOLU' and immeuble_id = cast(:id as uuid)",
                "id", immeuble));
        stats.put("ticketsUrgents", count(
                "select count(*) from ticket where statut <> 'RESOLU' and priorite = 'URGENTE' and immeuble_id = cast(:id as uuid)",
                "id", immeuble));
        stats.put("lignesEnRetard", count("""
                select count(*) from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id
                where a.statut = 'EMIS' and a.immeuble_id = cast(:id as uuid) and a.date_limite < current_date
                  and l.montant > coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)
                """, "id", immeuble));
        return stats;
    }

    private Map<String, Long> coproprietaireStats(String uid, String email, String immeuble) {
        Map<String, Long> stats = new LinkedHashMap<>();
        UUID coproId = jdbc.sql("""
                        select c.id from coproprietaire c
                        where (c.user_id = cast(:uid as uuid) or lower(c.email) = lower(:email))
                          and exists (select 1 from proprietaire_lot pl join lot l on l.id = pl.lot_id
                                      where pl.coproprietaire_id = c.id and l.immeuble_id = cast(:immeuble as uuid))
                        order by (c.user_id is not null) desc
                        limit 1
                        """)
                .param("uid", uid)
                .param("email", email)
                .param("immeuble", immeuble)
                .query((rs, n) -> rs.getObject("id", UUID.class))
                .optional().orElse(null);
        if (coproId == null) {
            stats.put("lots", 0L);
            stats.put("immeubles", 0L);
            stats.put("soldeDu", 0L);
            stats.put("ticketsOuverts", count(
                    "select count(*) from ticket where cree_par = cast(:uid as uuid) and statut <> 'RESOLU' and immeuble_id = cast(:immeuble as uuid)",
                    "uid", uid, "immeuble", immeuble));
            return stats;
        }
        String id = coproId.toString();
        stats.put("lots", count("""
                select count(*) from proprietaire_lot pl join lot l on l.id = pl.lot_id
                where pl.coproprietaire_id = cast(:id as uuid) and l.immeuble_id = cast(:immeuble as uuid)
                  and (pl.date_fin is null or pl.date_fin >= current_date)
                """, "id", id, "immeuble", immeuble));
        stats.put("immeubles", count("""
                select count(distinct lt.immeuble_id) from lot lt
                join proprietaire_lot pl on pl.lot_id = lt.id
                where pl.coproprietaire_id = cast(:id as uuid) and lt.immeuble_id = cast(:immeuble as uuid)
                  and (pl.date_fin is null or pl.date_fin >= current_date)
                """, "id", id, "immeuble", immeuble));
        BigDecimal solde = jdbc.sql("""
                        select coalesce(sum(l.montant - coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)), 0)
                        from appel_fonds_ligne l
                        join appel_fonds a on a.id = l.appel_fonds_id
                        join proprietaire_lot pl on pl.lot_id = l.lot_id and (pl.date_fin is null or pl.date_fin >= current_date)
                        where pl.coproprietaire_id = cast(:id as uuid) and a.statut = 'EMIS'
                          and a.immeuble_id = cast(:immeuble as uuid)
                        """)
                .param("id", id).param("immeuble", immeuble).query(BigDecimal.class).single();
        stats.put("soldeDu", (solde == null ? BigDecimal.ZERO : solde).longValue());
        stats.put("ticketsOuverts", count(
                "select count(*) from ticket where cree_par = cast(:uid as uuid) and statut <> 'RESOLU' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
        return stats;
    }

    private Map<String, Long> prestataireStats(String uid, String immeuble) {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("ticketsAssignes", count(
                "select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut <> 'RESOLU' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
        stats.put("enCours", count(
                "select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'EN_COURS' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
        stats.put("enAttente", count(
                "select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'ATTENTE_FOURNISSEUR' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
        stats.put("urgents", count(
                "select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut <> 'RESOLU' and priorite = 'URGENTE' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
        stats.put("resolus", count(
                "select count(*) from ticket where assigne_a = cast(:uid as uuid) and statut = 'RESOLU' and immeuble_id = cast(:immeuble as uuid)",
                "uid", uid, "immeuble", immeuble));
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

    private BigDecimal decimal(String sql, String... params) {
        JdbcClient.StatementSpec spec = jdbc.sql(sql);
        for (int i = 0; i + 1 < params.length; i += 2) {
            spec = spec.param(params[i], params[i + 1]);
        }
        BigDecimal value = spec.query(BigDecimal.class).single();
        return value == null ? BigDecimal.ZERO : value;
    }

    public record DashboardResponse(Role role, String name, Map<String, Long> stats) {
    }
}
