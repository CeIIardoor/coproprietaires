package ma.copro.user;

import java.time.Instant;
import java.util.UUID;

public record UserView(UUID id, String email, String fullName, String phone, Role role, boolean enabled,
                       UUID immeubleId, Instant createdAt) {

    public static UserView from(UserEntity user) {
        return new UserView(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getRole(),
                user.isEnabled(), user.getImmeubleId(), user.getCreatedAt());
    }
}
