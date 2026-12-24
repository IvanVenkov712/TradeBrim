package ivan.tradebrim.portfolio.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PortfolioCreateRequestTest {
    private static ValidatorFactory validatorFactory;

    @BeforeAll
    static void openValidatorFactory() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "AB", "Trading!"})
    void rejectsMissingOrInvalidName(String name) {
        assertInvalidProperty(new PortfolioCreateRequest(name, BigDecimal.ONE), "name");
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 50})
    void acceptsNameLengthBoundariesWithPositiveCash(int length) {
        var request = new PortfolioCreateRequest("A".repeat(length), new BigDecimal("0.01"));

        assertThat(validatorFactory.getValidator().validate(request)).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-0.01"})
    void rejectsMissingOrNonPositiveInitialCash(BigDecimal cash) {
        assertInvalidProperty(new PortfolioCreateRequest("Trading_1 - Practice", cash), "initialCash");
    }

    private void assertInvalidProperty(PortfolioCreateRequest request, String property) {
        assertThat(validatorFactory.getValidator().validate(request))
            .extracting(ConstraintViolation::getPropertyPath)
            .extracting(Object::toString)
            .containsExactly(property);
    }
}
