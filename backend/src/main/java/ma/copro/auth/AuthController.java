package ma.copro.auth;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import ma.copro.tenant.TenantService;
import ma.copro.user.Role;
import ma.copro.user.UserEntity;
import ma.copro.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TenantService tenantService;

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                          TenantService tenantService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tenantService = tenantService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        Optional<UserEntity> found = users.findByEmailIgnoreCase(request.email().trim());
        if (found.isEmpty() || !found.get().isEnabled()
                || !passwordEncoder.matches(request.password(), found.get().getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Email ou mot de passe incorrect"));
        }
        UserEntity user = found.get();
        if (tenantService.parseHost(httpRequest).admin()) {
            if (user.getRole() != Role.ADMIN) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("error", "Ce compte n'est pas un compte administrateur"));
            }
            JwtService.IssuedToken issued = jwtService.issue(user);
            return ResponseEntity.ok(new LoginResponse(issued.token(), "Bearer", issued.expiresInSeconds(),
                    UserMe.from(user)));
        }
        TenantService.TenantBuilding building = tenantService.resolve(httpRequest).orElse(null);
        if (building == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Immeuble introuvable pour cette adresse"));
        }
        if (user.getRole() == Role.ADMIN || user.getImmeubleId() == null
                || !building.id().equals(user.getImmeubleId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Ce compte n'appartient pas a cet immeuble"));
        }
        JwtService.IssuedToken issued = jwtService.issue(user);
        return ResponseEntity.ok(new LoginResponse(issued.token(), "Bearer", issued.expiresInSeconds(),
                UserMe.from(user)));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal Jwt jwt) {
        return users.findByEmailIgnoreCase(jwt.getSubject())
                .<ResponseEntity<?>>map(user -> ResponseEntity.ok(UserMe.from(user)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Compte introuvable")));
    }

    public record LoginRequest(
            @NotBlank(message = "L'email est obligatoire") @Email(message = "Email invalide") String email,
            @NotBlank(message = "Le mot de passe est obligatoire") String password) {
    }

    public record UserMe(UUID id, String email, String fullName, String phone, Role role, UUID immeubleId) {

        static UserMe from(UserEntity user) {
            return new UserMe(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getRole(),
                    user.getImmeubleId());
        }
    }

    public record LoginResponse(String token, String tokenType, long expiresInSeconds, UserMe user) {
    }
}
