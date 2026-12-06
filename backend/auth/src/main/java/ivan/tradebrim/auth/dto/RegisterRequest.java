package ivan.tradebrim.auth.dto;

import ivan.tradebrim.auth.domain.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank
    @Size(min = 3, max = 64)
    // @Pattern(regexp = "")
    String username,

    @NotBlank
    String fullName,

    @NotBlank
    // @Pattern(regexp = "")
    String email,

    @NotBlank
    @Size(min = 8, max = 72)
    // @Pattern(regexp = "sth to contain specials, ect, ...")
    String password
) {}
