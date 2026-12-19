package ivan.tradebrim.auth.service;

import ivan.tradebrim.auth.domain.User;
import ivan.tradebrim.auth.dto.UserResponse;
import ivan.tradebrim.auth.exception.authorization.UnauthorizedException;
import ivan.tradebrim.auth.exception.authorization.UserNotActiveException;
import ivan.tradebrim.auth.exception.notfound.EmailNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UserIdNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UsernameNotFoundException;
import ivan.tradebrim.auth.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserResponse getActiveUserByEmail(String email) throws EmailNotFoundException {
        User user = userRepository.findByEmail(email).orElseThrow(
            () -> new EmailNotFoundException(email)
        );
        validateUserActive(user);
        return UserResponse.of(user);
    }

    public UserResponse getActiveUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username).orElseThrow(
            () -> new UsernameNotFoundException(username)
        );
        validateUserActive(user);
        return UserResponse.of(user);
    }

    public UserResponse getActiveUserById(UUID id) throws UserIdNotFoundException {
        User user = userRepository.findById(id).orElseThrow(
            () -> new UserIdNotFoundException(id)
        );
        validateUserActive(user);
        return UserResponse.of(user);
    }

    private void validateUserActive(User user) {
        if (!user.isActive()) {
            throw new UserNotActiveException();
        }
    }
}
