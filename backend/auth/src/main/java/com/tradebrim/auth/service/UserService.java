package com.tradebrim.auth.service;

import com.tradebrim.auth.domain.User;
import com.tradebrim.auth.dto.UserResponse;
import com.tradebrim.auth.exception.authorization.UserNotActiveException;
import com.tradebrim.auth.exception.notfound.EmailNotFoundException;
import com.tradebrim.auth.exception.notfound.UserIdNotFoundException;
import com.tradebrim.auth.exception.notfound.UsernameNotFoundException;
import com.tradebrim.auth.repository.UserRepository;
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
