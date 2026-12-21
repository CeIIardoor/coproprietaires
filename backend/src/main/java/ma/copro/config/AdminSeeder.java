package ma.copro.config;

import java.util.Locale;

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
 * Cree le compte administrateur de la plateforme a partir de ADMIN_EMAIL et ADMIN_PASSWORD.
 * Ne modifie pas un compte existant.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties properties;

    public AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder, AdminProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.email() == null || properties.email().isBlank()
                || properties.password() == null || properties.password().isBlank()) {
            return;
        }
        String email = properties.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        if (properties.password().length() < 8) {
            log.warn("ADMIN_PASSWORD doit contenir au moins 8 caracteres : compte administrateur non cree");
            return;
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName("Administrateur");
        user.setRole(Role.ADMIN);
        user.setPasswordHash(passwordEncoder.encode(properties.password()));
        users.save(user);
        log.info("Compte administrateur cree : {}", email);
    }
}
