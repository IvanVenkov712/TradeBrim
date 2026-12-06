package ivan.tradebrim.auth.dto;

public record UserResponse(
    String username,
    String email,
    String fullName
) {
}
