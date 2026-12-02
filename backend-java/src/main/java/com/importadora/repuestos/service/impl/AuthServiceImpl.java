package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.LoginRequest;
import com.importadora.repuestos.dto.TokenResponse;
import com.importadora.repuestos.entity.RefreshTokenEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.RefreshTokenRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.AuthService;
import com.importadora.repuestos.service.TokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID_CREDENTIALS = "Credenciales inválidas";

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final Duration refreshTtl;

    public AuthServiceImpl(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            @Value("${app.jwt.refresh-ttl:P7D}") Duration refreshTtl) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.refreshTtl = refreshTtl;
    }

    @Override
    @Transactional
    public TokenResponse login(LoginRequest request) {
        UserEntity user = users.findByEmailIgnoreCase(request.email())
                .filter(UserEntity::isActive)
                .orElseThrow(() -> new BusinessRuleException(INVALID_CREDENTIALS));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessRuleException(INVALID_CREDENTIALS);
        }
        return issue(user);
    }

    @Override
    @Transactional
    public TokenResponse refresh(String refreshToken) {
        String hash = sha256(refreshToken);
        RefreshTokenEntity token = refreshTokens.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> new BusinessRuleException("Refresh token inválido"));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            token.revoke();
            throw new BusinessRuleException("Refresh token expirado");
        }
        UserEntity user = users.findById(token.getUserId())
                .filter(UserEntity::isActive)
                .orElseThrow(() -> new BusinessRuleException("Usuario inactivo"));

        // Rotación: el token usado no vuelve a servir.
        token.revoke();
        return issue(user);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.findByTokenHashAndRevokedFalse(sha256(refreshToken))
                .ifPresent(RefreshTokenEntity::revoke);
    }

    private TokenResponse issue(UserEntity user) {
        String accessToken = tokenService.createAccessToken(user);
        String rawRefresh = newRefreshToken();
        refreshTokens.save(new RefreshTokenEntity(
                user.getId(), sha256(rawRefresh), Instant.now().plus(refreshTtl)));
        return new TokenResponse(accessToken, rawRefresh, tokenService.accessTtlSeconds());
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no disponible", ex);
        }
    }
}
