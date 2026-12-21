package ma.copro.document;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final JdbcClient jdbc;

    public DocumentController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<DocumentView> list(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.sql(
                "select d.id, d.immeuble_id, i.nom as immeuble_nom, d.titre, d.type, d.fichier_url, d.taille_ko, d.date_document "
                        + "from document d join immeuble i on i.id = d.immeuble_id "
                        + "where d.immeuble_id = cast(:id as uuid) "
                        + "order by d.date_document desc, d.titre")
                .param("id", jwt.getClaimAsString("immeuble"))
                .query((rs, n) -> new DocumentView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("immeuble_id", UUID.class),
                        rs.getString("immeuble_nom"),
                        rs.getString("titre"),
                        rs.getString("type"),
                        rs.getString("fichier_url"),
                        rs.getObject("taille_ko", Integer.class),
                        rs.getObject("date_document", LocalDate.class)))
                .list();
    }

    public record DocumentView(UUID id, UUID immeubleId, String immeubleNom, String titre, String type,
                               String fichierUrl, Integer tailleKo, LocalDate dateDocument) {
    }
}
