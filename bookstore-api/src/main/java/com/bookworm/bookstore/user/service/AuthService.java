package com.bookworm.bookstore.user.service;

import com.bookworm.bookstore.common.events.UserRegisteredEvent;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.UnauthorizedException;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.security.IssuedToken;
import com.bookworm.bookstore.security.JwtService;
import com.bookworm.bookstore.user.domain.Role;
import com.bookworm.bookstore.user.domain.RevokedToken;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.dto.AuthResponse;
import com.bookworm.bookstore.user.dto.LoginRequest;
import com.bookworm.bookstore.user.dto.RegisterRequest;
import com.bookworm.bookstore.user.dto.UserProfileResponse;
import com.bookworm.bookstore.user.repository.RevokedTokenRepository;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final UserRepository userRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ApplicationEventPublisher events;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AuthService(UserRepository userRepository, RevokedTokenRepository revokedTokenRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService, ApplicationEventPublisher events,
                       CurrentUser currentUser, Clock clock) {
        this.userRepository = userRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.events = events;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalise(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, "Email is already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setPhone(request.phone());
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user = userRepository.saveAndFlush(user);
        events.publishEvent(new UserRegisteredEvent(user.getId()));
        log.info("user registered id={}", user.getId());
        return toAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(normalise(request.email()))
                .filter(User::isEnabled)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, BAD_CREDENTIALS));
        log.info("user logged in id={}", user.getId());
        return toAuthResponse(user);
    }

    /** Revokes the caller's token; idempotent. */
    @Transactional
    public void logout() {
        Long userId = currentUser.requireUserId();
        String jti = currentUser.tokenId()
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Full authentication is required"));
        if (revokedTokenRepository.existsById(jti)) {
            return;
        }
        RevokedToken revoked = new RevokedToken();
        revoked.setJti(jti);
        revoked.setUserId(userId);
        revoked.setExpiresAt(currentUser.tokenExpiry().orElse(Instant.now(clock)));
        revoked.setRevokedAt(Instant.now(clock));
        revokedTokenRepository.save(revoked);
        log.info("user logged out id={}", userId);
    }

    private AuthResponse toAuthResponse(User user) {
        IssuedToken token = jwtService.issue(user);
        return AuthResponse.bearer(token.token(), token.expiresInSeconds(),
                UserProfileResponse.from(user));
    }

    static String normalise(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
