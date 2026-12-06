package ivan.tradebrim.auth.dto;

import ivan.tradebrim.auth.domain.User;

public record UserResponse(
    String username,
    String email,
    String fullName
) {
    public static UserResponse of(User user) {
        return new UserResponse(
            user.getUsername(), user.getEmail(), user.getFullName()
        );
    }
}
