package com.tradebrim.auth.service;

import com.tradebrim.auth.domain.User;
import com.tradebrim.auth.dto.LoginRequest;
import com.tradebrim.auth.dto.RegisterRequest;
import com.tradebrim.auth.dto.TokenResponse;
import com.tradebrim.auth.exception.alreadyexists.EmailAlreadyExistsException;
import com.tradebrim.auth.exception.authorization.UnauthorizedException;
import com.tradebrim.auth.exception.alreadyexists.UsernameAlreadyExistsException;
import com.tradebrim.auth.repository.UserRepository;
import com.tradebrim.auth.util.ConstraintValidationUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuthenticationManager authenticationManager,
        JwtService jwtService) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public void register(RegisterRequest request) {
        validateRegisterRequest(request);

        String passwordHash = passwordEncoder.encode(
            request.password()
        );

        var user = User.of(
            request.username(),
            request.email(),
            request.fullName(),
            passwordHash
        );

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            String constraintName = ConstraintValidationUtils.getConstraintName(e);
            if ("uk_users_username".equals(constraintName)) {
                throw new UsernameAlreadyExistsException(request.username());
            } else if ("uk_users_email".equals(constraintName)) {
                throw new EmailAlreadyExistsException(request.email());
            } else {
                throw new RuntimeException(e);
            }
        }
    }

    public TokenResponse login(LoginRequest request) {

        Authentication authentication;

        try {
            authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    request.username(),
                    request.password()
                )
            );
        } catch (BadCredentialsException e) {
            throw new UnauthorizedException();
        }

        String token = jwtService.generateToken(authentication);

        return new TokenResponse(token, "Bearer", jwtService.getExpirationSeconds());
    }

    private void validateRegisterRequest(RegisterRequest request) {
        if (request.password()
            .getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Password is too long"
            );
        }

        if (userRepository.existsByUsername(request.username())) {
            throw new UsernameAlreadyExistsException(request.username());
        }

        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyExistsException(request.email());
        }
    }
}
