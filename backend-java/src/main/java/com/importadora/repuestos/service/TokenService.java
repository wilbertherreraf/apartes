package com.importadora.repuestos.service;

import com.importadora.repuestos.entity.UserEntity;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final Duration accessTtl;

    public TokenService(
            JwtEncoder jwtEncoder,
            @Value("${app.jwt.access-ttl:PT30M}") Duration accessTtl) {
        this.jwtEncoder = jwtEncoder;
        this.accessTtl = accessTtl;
    }

    public String createAccessToken(UserEntity user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("repuestos-api")
                .issuedAt(now)
                .expiresAt(now.plus(accessTtl))
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTtlSeconds() {
        return accessTtl.toSeconds();
    }
}
