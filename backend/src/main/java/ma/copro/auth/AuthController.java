package ma.copro.auth;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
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

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        Optional<UserEntity> found = users.findByEmailIgnoreCase(request.email().trim());
        if (found.isEmpty() || !found.get().isEnabled()
                || !passwordEncoder.matches(request.password(), found.get().getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Email ou mot de passe incorrect"));
        }
        UserEntity user = found.get();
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

    public record UserMe(UUID id, String email, String fullName, String phone, Role role) {

        static UserMe from(UserEntity user) {
            return new UserMe(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getRole());
        }
    }

    public record LoginResponse(String token, String tokenType, long expiresInSeconds, UserMe user) {
    }
}
