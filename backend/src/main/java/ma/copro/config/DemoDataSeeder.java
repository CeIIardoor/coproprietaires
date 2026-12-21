package ma.copro.config;

import java.util.List;
import java.util.UUID;

import ma.copro.user.Role;
import ma.copro.user.UserEntity;
import ma.copro.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cree les comptes de demonstration par immeuble si la table est vide pour ce role.
 * Chaque compte appartient a un seul immeuble. Desactivable avec DEMO_SEED=false.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SeedProperties properties;
    private final JdbcClient jdbc;

    public DemoDataSeeder(UserRepository users, PasswordEncoder passwordEncoder, SeedProperties properties,
                          JdbcClient jdbc) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled() || properties.password() == null || properties.password().isBlank()) {
            return;
        }
        List<Building> buildings = jdbc.sql("select id, slug from immeuble order by slug")
                .query((rs, n) -> new Building(rs.getObject("id", UUID.class), rs.getString("slug")))
                .list();
        if (!buildings.isEmpty()) {
            Building first = buildings.stream()
                    .filter(building -> "almanar".equals(building.slug()))
                    .findFirst()
                    .orElse(buildings.get(0));
            UUID coproBuilding = jdbc.sql("""
                            select l.immeuble_id
                            from coproprietaire c
                            join proprietaire_lot pl on pl.coproprietaire_id = c.id
                            join lot l on l.id = pl.lot_id
                            where lower(c.email) = lower(:email)
                            order by pl.date_debut desc
                            limit 1
                            """)
                    .param("email", "coproprietaire@demo.ma")
                    .query(UUID.class)
                    .optional()
                    .orElse(first.id());
            ensureAccount("syndic@demo.ma", "Syndic Demo", "0600000001", Role.SYNDIC, first.id());
            ensureAccount("coproprietaire@demo.ma", "Coproprietaire Demo", "0600000002", Role.COPROPRIETAIRE,
                    coproBuilding);
            ensureAccount("prestataire@demo.ma", "Prestataire Demo", "0600000003", Role.PRESTATAIRE, first.id());
            for (Building building : buildings) {
                if (building.id().equals(first.id())) {
                    continue;
                }
                ensureAccount("syndic." + building.slug() + "@demo.ma", "Syndic Demo " + building.slug(),
                        "0600000001", Role.SYNDIC, building.id());
            }
        }
        linkDemoData();
    }

    private void ensureAccount(String email, String fullName, String phone, Role role, UUID immeubleId) {
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPhone(phone);
        user.setRole(role);
        user.setImmeubleId(immeubleId);
        user.setPasswordHash(passwordEncoder.encode(properties.password()));
        users.save(user);
        log.info("Compte de demonstration cree : {} ({})", email, role);
    }

    /** Relie les donnees de demonstration (V5) aux comptes de demonstration quand ils existent. */
    private void linkDemoData() {
        jdbc.sql("update coproprietaire c set user_id = u.id from app_user u "
                + "where lower(u.email) = lower(c.email) and c.user_id is null").update();
        List<String> ticketsCopro = List.of(
                "Proprete cage escalier bloc B", "Ampoule hall d'entree grillee", "Minuterie cage escalier en panne");
        List<String> ticketsPrestataire = List.of(
                "Fuite plafond appartement B4", "Panne ascenseur bloc A", "Portail parking qui grince");
        jdbc.sql("update ticket t set cree_par = u.id from app_user u "
                        + "where u.email = :email and t.cree_par is null and t.titre in (:titres)")
                .param("email", "coproprietaire@demo.ma")
                .param("titres", ticketsCopro)
                .update();
        jdbc.sql("update ticket t set assigne_a = u.id from app_user u "
                        + "where u.email = :email and t.assigne_a is null and t.titre in (:titres)")
                .param("email", "prestataire@demo.ma")
                .param("titres", ticketsPrestataire)
                .update();
    }

    private record Building(UUID id, String slug) {
    }
}
