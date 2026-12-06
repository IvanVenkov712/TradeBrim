package ivan.tradebrim.auth.controller;

import ivan.tradebrim.auth.domain.User;
import ivan.tradebrim.auth.domain.UserPrincipal;
import ivan.tradebrim.auth.dto.UserResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/users")
public class UserController {

    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        if (userPrincipal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        User user = userPrincipal.getUser();
        return new UserResponse(
            userPrincipal.getUsername(),
            user.getEmail(),
            user.getFullName()
        );
    }
}
