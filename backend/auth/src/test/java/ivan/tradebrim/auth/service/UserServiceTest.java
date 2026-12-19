package ivan.tradebrim.auth.service;

import ivan.tradebrim.auth.domain.User;
import ivan.tradebrim.auth.dto.UserResponse;
import ivan.tradebrim.auth.enums.UserRole;
import ivan.tradebrim.auth.exception.authorization.UserNotActiveException;
import ivan.tradebrim.auth.exception.notfound.EmailNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UserIdNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UsernameNotFoundException;
import ivan.tradebrim.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final UUID USER_ID = UUID.fromString("8ca7b19c-adf2-4c7a-b158-a9f08f5b544a");
    private static final String USERNAME = "trader_one";
    private static final String EMAIL = "trader@example.test";
    private static final String FULL_NAME = "Example Trader";
    private static final UserResponse PROFILE = new UserResponse(USERNAME, EMAIL, FULL_NAME);

    private final User activeUser = User.of(USERNAME, EMAIL, FULL_NAME, "password-hash");
    private final User inactiveUser = new User(USERNAME, EMAIL, FULL_NAME, "password-hash", false, UserRole.TRADER);

    @Mock
    private UserRepository users;

    @InjectMocks
    private UserService userService;

    @Test
    void returnsActiveUserByEmail() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));

        assertThat(userService.getActiveUserByEmail(EMAIL)).isEqualTo(PROFILE);
    }

    @Test
    void reportsMissingUserByEmail() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getActiveUserByEmail(EMAIL))
            .isInstanceOf(EmailNotFoundException.class)
            .hasMessageContaining(EMAIL);
    }

    @Test
    void rejectsInactiveUserByEmail() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> userService.getActiveUserByEmail(EMAIL))
            .isInstanceOf(UserNotActiveException.class);
    }

    @Test
    void returnsActiveUserByUsername() {
        when(users.findByUsername(USERNAME)).thenReturn(Optional.of(activeUser));

        assertThat(userService.getActiveUserByUsername(USERNAME)).isEqualTo(PROFILE);
    }

    @Test
    void reportsMissingUserByUsername() {
        when(users.findByUsername(USERNAME)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getActiveUserByUsername(USERNAME))
            .isInstanceOf(UsernameNotFoundException.class)
            .hasMessageContaining(USERNAME);
    }

    @Test
    void rejectsInactiveUserByUsername() {
        when(users.findByUsername(USERNAME)).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> userService.getActiveUserByUsername(USERNAME))
            .isInstanceOf(UserNotActiveException.class);
    }

    @Test
    void returnsActiveUserById() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(activeUser));

        assertThat(userService.getActiveUserById(USER_ID)).isEqualTo(PROFILE);
    }

    @Test
    void reportsMissingUserById() {
        when(users.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getActiveUserById(USER_ID))
            .isInstanceOf(UserIdNotFoundException.class)
            .hasMessageContaining(USER_ID.toString());
    }

    @Test
    void rejectsInactiveUserById() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> userService.getActiveUserById(USER_ID))
            .isInstanceOf(UserNotActiveException.class);
    }
}
