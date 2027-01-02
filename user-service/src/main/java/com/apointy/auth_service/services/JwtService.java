package com.apointy.auth_service.services;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    @Value("${security.jwt.secret-key}")
    private String secretKey;

    @Value("${security.jwt.expiration-access-token-time}")
    private long jwtExpirationAccessToken;

    @Value("${security.jwt.expiration-refresh-token-time}")
    private long jwtExpirationRefreshToken;
    
    public long getJwtExpirationRefreshToken() {
      return jwtExpirationRefreshToken;
    }

    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(String userId, String type) {
        Long expiration = 0L;
        if(type.equals("access")) expiration = jwtExpirationAccessToken;
        else if(type.equals("refresh")) expiration = jwtExpirationRefreshToken;
        return Jwts.builder()
                .id(UUID.randomUUID().toString()) 
                .subject(userId)                        
                .claim("type", type)
                .issuedAt(new Date())                    
                .expiration(new Date(System.currentTimeMillis() + expiration))                 
                .signWith(getKey())                            
                .compact();
    }

    public Claims parseAndValidate(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getKey())   
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (!expectedType.equals(claims.get("type"))) {    
              throw new JwtException("Wrong token type");
            }
            return claims;
        } catch (ExpiredJwtException e) {
            throw new RuntimeException("Token expired", e);
        } catch (JwtException e) {
            throw new RuntimeException("Invalid token", e);
        }
    }

    public String extractUserId(String token, String expectedType) {
        return parseAndValidate(token, expectedType).getSubject();
    }
}
