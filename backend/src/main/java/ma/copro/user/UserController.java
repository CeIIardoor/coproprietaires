package ma.copro.user;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestion des comptes de l'immeuble. Reserve au syndic.
 */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('SYNDIC')")
public class UserController {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserController(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    public List<UserView> list(@AuthenticationPrincipal Jwt jwt) {
        UUID immeubleId = UUID.fromString(jwt.getClaimAsString("immeuble"));
        return users.findByImmeubleId(immeubleId,
                        Sort.by("role").ascending().and(Sort.by("fullName").ascending()))
                .stream()
                .map(UserView::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody CreateUserRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        if (request.role() == Role.ADMIN) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "Role invalide"));
        }
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Un compte existe deja avec cet email"));
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        user.setRole(request.role());
        user.setImmeubleId(UUID.fromString(jwt.getClaimAsString("immeuble")));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        return ResponseEntity.status(HttpStatus.CREATED).body(UserView.from(users.save(user)));
    }

    public record CreateUserRequest(
            @NotBlank(message = "Le nom complet est obligatoire") String fullName,
            @NotBlank(message = "L'email est obligatoire") @Email(message = "Email invalide") String email,
            String phone,
            @NotNull(message = "Le role est obligatoire") Role role,
            @NotBlank(message = "Le mot de passe est obligatoire")
            @Size(min = 8, message = "Le mot de passe doit contenir au moins 8 caracteres") String password) {
    }
}
