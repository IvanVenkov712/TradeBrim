package ivan.tradebrim.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank
    @Size(min = 3, max = 64)
    @Pattern(
        regexp = "^[a-zA-Z][a-zA-Z0-9_]{2,29}$",
        message = "Invalid username format"
    )
    String username,

    @NotBlank
    @Size(min = 3, max = 64)
    String fullName,

    @NotBlank
    @Email
    @Size(max = 255)
    String email,

    @NotBlank
    @Size(min = 12, max = 128)
    // @Pattern(regexp = "sth to contain specials, ect, ...")
    String password
) {

}
