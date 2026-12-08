package ivan.tradebrim.auth.service;

import ivan.tradebrim.auth.dto.LoginRequest;
import ivan.tradebrim.auth.dto.RegisterRequest;
import ivan.tradebrim.auth.exception.alreadyexists.EmailAlreadyExistsException;
import ivan.tradebrim.auth.exception.alreadyexists.UsernameAlreadyExistsException;
import ivan.tradebrim.auth.exception.authorization.UnauthorizedException;
import ivan.tradebrim.auth.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.SQLException;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final RegisterRequest ACCOUNT = new RegisterRequest(
        "trader_one", "Example Trader", "trader@example.test", "valid-password"
    );

    @Mock
    private UserRepository users;

    @Mock
    private PasswordEncoder passwords;

    @Mock
    private AuthenticationManager authentication;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @ParameterizedTest
    @MethodSource("duplicateConstraints")
    void translatesDuplicateDetectedOnFlush(String constraint, Class<? extends RuntimeException> expected) {
        when(users.existsByUsername(ACCOUNT.username())).thenReturn(false);
        when(users.existsByEmail(ACCOUNT.email())).thenReturn(false);
        when(passwords.encode(ACCOUNT.password())).thenReturn("password-hash");
        var violation = new ConstraintViolationException(
            "Unique constraint violation", new SQLException("Duplicate key", "23505"), constraint
        );
        when(users.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("Duplicate user", violation));

        assertThatThrownBy(() -> authService.register(ACCOUNT)).isInstanceOf(expected);
    }

    private static Stream<Arguments> duplicateConstraints() {
        return Stream.of(
            Arguments.of("uk_users_username", UsernameAlreadyExistsException.class),
            Arguments.of("uk_users_email", EmailAlreadyExistsException.class)
        );
    }

    @Test
    void rejectsExistingUsernameBeforeHashingOrSaving() {
        when(users.existsByUsername(ACCOUNT.username())).thenReturn(true);

        assertThatThrownBy(() -> authService.register(ACCOUNT)).isInstanceOf(UsernameAlreadyExistsException.class);
        verifyNoInteractions(passwords);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void rejectsExistingEmailBeforeHashingOrSaving() {
        when(users.existsByUsername(ACCOUNT.username())).thenReturn(false);
        when(users.existsByEmail(ACCOUNT.email())).thenReturn(true);

        assertThatThrownBy(() -> authService.register(ACCOUNT)).isInstanceOf(EmailAlreadyExistsException.class);
        verifyNoInteractions(passwords);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void rejectsBadCredentialsWithoutIssuingToken() {
        var request = new LoginRequest(ACCOUNT.username(), ACCOUNT.password());
        var credentials = new UsernamePasswordAuthenticationToken(request.username(), request.password());
        when(authentication.authenticate(credentials)).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request)).isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(jwtService);
    }
}
