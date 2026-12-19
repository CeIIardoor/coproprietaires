package ma.copro.config;

import java.util.List;

import ma.copro.user.Role;
import ma.copro.user.UserEntity;
import ma.copro.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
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

    public DemoDataSeeder(UserRepository users, PasswordEncoder passwordEncoder, SeedProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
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
    }

    private record DemoAccount(String email, String fullName, String phone, Role role) {
    }
}
