package ivan.tradebrim.auth.service;

import ivan.tradebrim.auth.domain.User;
import ivan.tradebrim.auth.dto.UserResponse;
import ivan.tradebrim.auth.exception.notfound.EmailNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UserIdNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UserNotFoundException;
import ivan.tradebrim.auth.exception.notfound.UsernameNotFoundException;
import ivan.tradebrim.auth.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserResponse getUserByEmail(String email) throws EmailNotFoundException {
        User user = userRepository.findByEmail(email).orElseThrow(
            () -> new EmailNotFoundException(email)
        );
        return UserResponse.of(user);
    }

    public UserResponse getUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username).orElseThrow(
            () -> new UsernameNotFoundException(username)
        );
        return UserResponse.of(user);
    }

    public UserResponse getUserById(Long id) throws UserIdNotFoundException {
        User user = userRepository.findById(id).orElseThrow(
            () -> new UserIdNotFoundException(id)
        );
        return UserResponse.of(user);
    }
}
