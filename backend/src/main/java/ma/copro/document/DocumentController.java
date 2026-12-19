package ma.copro.document;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final JdbcClient jdbc;

    public DocumentController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<DocumentView> list(@RequestParam(required = false) UUID immeubleId) {
        boolean filtered = immeubleId != null;
        JdbcClient.StatementSpec spec = jdbc.sql(
                "select d.id, d.immeuble_id, i.nom as immeuble_nom, d.titre, d.type, d.fichier_url, d.taille_ko, d.date_document "
                        + "from document d join immeuble i on i.id = d.immeuble_id"
                        + (filtered ? " where d.immeuble_id = cast(:id as uuid)" : "")
                        + " order by d.date_document desc, d.titre");
        if (filtered) {
            spec = spec.param("id", immeubleId.toString());
        }
        return spec.query((rs, n) -> new DocumentView(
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
