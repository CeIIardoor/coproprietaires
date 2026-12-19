package ma.copro.config;

import java.util.List;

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
 * Cree un compte de demonstration par role si la table est vide pour ce role.
 * Desactivable avec DEMO_SEED=false.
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
        List<DemoAccount> accounts = List.of(
                new DemoAccount("syndic@demo.ma", "Syndic Demo", "0600000001", Role.SYNDIC),
                new DemoAccount("coproprietaire@demo.ma", "Coproprietaire Demo", "0600000002", Role.COPROPRIETAIRE),
                new DemoAccount("prestataire@demo.ma", "Prestataire Demo", "0600000003", Role.PRESTATAIRE));
        for (DemoAccount account : accounts) {
            if (users.existsByEmailIgnoreCase(account.email())) {
                continue;
            }
            UserEntity user = new UserEntity();
            user.setEmail(account.email());
            user.setFullName(account.fullName());
            user.setPhone(account.phone());
            user.setRole(account.role());
            user.setPasswordHash(passwordEncoder.encode(properties.password()));
            users.save(user);
            log.info("Compte de demonstration cree : {} ({})", account.email(), account.role());
        }
        linkDemoData();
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

    private record DemoAccount(String email, String fullName, String phone, Role role) {
    }
}
