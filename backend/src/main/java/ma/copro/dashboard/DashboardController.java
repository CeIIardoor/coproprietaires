package ma.copro.dashboard;

import java.util.Map;

import ma.copro.user.Role;
import ma.copro.user.UserRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final UserRepository users;

    public DashboardController(UserRepository users) {
        this.users = users;
    }

    @GetMapping
    public DashboardResponse dashboard(@AuthenticationPrincipal Jwt jwt) {
        Role role = Role.valueOf(jwt.getClaimAsString("role"));
        String message = switch (role) {
            case SYNDIC -> "Espace syndic : gerez vos immeubles, appels de fonds et tickets.";
            case COPROPRIETAIRE -> "Espace coproprietaire : suivez vos charges, vos documents et signalez un incident.";
            case PRESTATAIRE -> "Espace prestataire : consultez les tickets qui vous sont assignes.";
        };
        Map<String, Long> stats = Map.of(
                "comptes", users.count(),
                "syndics", users.countByRole(Role.SYNDIC),
                "coproprietaires", users.countByRole(Role.COPROPRIETAIRE),
                "prestataires", users.countByRole(Role.PRESTATAIRE));
        return new DashboardResponse(role, jwt.getClaimAsString("name"), message, stats);
    }

    public record DashboardResponse(Role role, String name, String message, Map<String, Long> stats) {
    }
}
