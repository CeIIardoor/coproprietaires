package ma.copro.immeuble;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ma.copro.common.Names;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/immeubles")
public class ImmeubleController {

    private final JdbcClient jdbc;

    public ImmeubleController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<ImmeubleSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.sql("""
                select i.id, i.nom, i.adresse, i.ville, i.nb_lots, i.nb_tantiemes,
                       (select count(*) from lot l where l.immeuble_id = i.id) as lots_reels,
                       (select coalesce(sum(l.tantiemes), 0) from lot l where l.immeuble_id = i.id) as tantiemes_reels,
                       (select count(distinct pl.coproprietaire_id)
                          from proprietaire_lot pl join lot l on l.id = pl.lot_id
                         where l.immeuble_id = i.id and (pl.date_fin is null or pl.date_fin >= current_date)) as nb_coproprietaires,
                       (select count(*) from ticket t where t.immeuble_id = i.id and t.statut <> 'RESOLU') as tickets_ouverts,
                       (select coalesce(sum(l.montant - coalesce((select sum(p.montant) from paiement p where p.ligne_id = l.id), 0)), 0)
                          from appel_fonds_ligne l join appel_fonds a on a.id = l.appel_fonds_id
                         where a.immeuble_id = i.id and a.statut = 'EMIS') as creances
                from immeuble i
                where i.id = cast(:id as uuid)
                order by i.nom
                """)
                .param("id", jwt.getClaimAsString("immeuble"))
                .query((rs, n) -> new ImmeubleSummary(
                        rs.getObject("id", UUID.class),
                        rs.getString("nom"),
                        rs.getString("adresse"),
                        rs.getString("ville"),
                        rs.getInt("nb_lots"),
                        rs.getInt("nb_tantiemes"),
                        rs.getInt("lots_reels"),
                        rs.getInt("tantiemes_reels"),
                        rs.getInt("nb_coproprietaires"),
                        rs.getInt("tickets_ouverts"),
                        rs.getBigDecimal("creances")))
                .list();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> detail(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        if (!id.toString().equals(jwt.getClaimAsString("immeuble"))) {
            return ResponseEntity.status(404).body(Map.of("error", "Immeuble introuvable"));
        }
        ImmeubleHeader header = jdbc.sql("""
                select i.id, i.nom, i.adresse, i.ville, i.nb_lots, i.nb_tantiemes,
                       (select coalesce(sum(l.tantiemes), 0) from lot l where l.immeuble_id = i.id) as tantiemes_reels
                from immeuble i where i.id = cast(:id as uuid)
                """)
                .param("id", id.toString())
                .query((rs, n) -> new ImmeubleHeader(
                        rs.getObject("id", UUID.class),
                        rs.getString("nom"),
                        rs.getString("adresse"),
                        rs.getString("ville"),
                        rs.getInt("nb_lots"),
                        rs.getInt("nb_tantiemes"),
                        rs.getInt("tantiemes_reels")))
                .optional()
                .orElse(null);
        if (header == null) {
            return ResponseEntity.status(404).body(Map.of("error", "Immeuble introuvable"));
        }
        List<LotView> lots = jdbc.sql("""
                select l.id, l.numero, l.type, l.etage, l.superficie, l.tantiemes,
                       c.id as copro_id, c.prenom, c.nom, c.email, c.telephone
                from lot l
                left join proprietaire_lot pl on pl.lot_id = l.id and (pl.date_fin is null or pl.date_fin >= current_date)
                left join coproprietaire c on c.id = pl.coproprietaire_id
                where l.immeuble_id = cast(:id as uuid)
                order by l.numero
                """)
                .param("id", id.toString())
                .query((rs, n) -> new LotView(
                        rs.getObject("id", UUID.class),
                        rs.getString("numero"),
                        rs.getString("type"),
                        rs.getObject("etage", Integer.class),
                        rs.getBigDecimal("superficie"),
                        rs.getInt("tantiemes"),
                        rs.getObject("copro_id", UUID.class),
                        Names.full(rs.getString("prenom"), rs.getString("nom")),
                        rs.getString("email"),
                        rs.getString("telephone")))
                .list();
        return ResponseEntity.ok(new ImmeubleDetail(header.id(), header.nom(), header.adresse(), header.ville(),
                header.nbLots(), header.nbTantiemes(), header.tantiemesReels(), lots));
    }

    public record ImmeubleSummary(UUID id, String nom, String adresse, String ville, int nbLots, int nbTantiemes,
                                  int lotsReels, int tantiemesReels, int nbCoproprietaires, int ticketsOuverts,
                                  BigDecimal creances) {
    }

    public record ImmeubleDetail(UUID id, String nom, String adresse, String ville, int nbLots, int nbTantiemes,
                                 int tantiemesReels, List<LotView> lots) {
    }

    public record LotView(UUID id, String numero, String type, Integer etage, BigDecimal superficie, int tantiemes,
                          UUID coproprietaireId, String coproprietaireNom, String coproprietaireEmail,
                          String coproprietaireTelephone) {
    }

    private record ImmeubleHeader(UUID id, String nom, String adresse, String ville, int nbLots, int nbTantiemes,
                                  int tantiemesReels) {
    }
}
