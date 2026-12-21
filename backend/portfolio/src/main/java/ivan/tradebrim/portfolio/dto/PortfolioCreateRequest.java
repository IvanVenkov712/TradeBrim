package ivan.tradebrim.portfolio.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PortfolioCreateRequest(
    @Pattern(
        regexp = "^[a-zA-Z0-9_\\- ]{3,50}$",
        message = """
            Portfolio name must be between 3 and 50 characters
            and can only contain letters, numbers,
            spaces, underscores, and hyphens."""
    )
    String name,

    @Positive(message = "Initial cash must be a positive value.")
    BigDecimal initialCash
) {
}
