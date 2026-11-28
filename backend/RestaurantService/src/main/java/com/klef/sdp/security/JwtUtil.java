package com.klef.sdp.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtUtil
{
    @Value("${jwt.secret:404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970}")
    private String secretKey;

    public String extractUsername(String token)
    {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractRole(String token)
    {
        return extractClaim(
            token,
            claims -> claims.get("role", String.class)
        );
    }

    public <T> T extractClaim(
        String token,
        Function<Claims, T> resolver
    )
    {
        return resolver.apply(extractAllClaims(token));
    }

    public boolean validateToken(String token)
    {
        try
        {
            extractAllClaims(token);
            return !isTokenExpired(token)
                && extractUsername(token) != null
                && isSupportedRole(extractRole(token));
        }
        catch (JwtException | IllegalArgumentException | NullPointerException e)
        {
            return false;
        }
    }

    private boolean isTokenExpired(String token)
    {
        return extractClaim(token, Claims::getExpiration)
            .before(new Date());
    }

    private boolean isSupportedRole(String role)
    {
        return "ROLE_CUSTOMER".equals(role)
            || "ROLE_REGIONAL_MANAGER".equals(role)
            || "ROLE_SUPER_ADMIN".equals(role);
    }

    private Claims extractAllClaims(String token)
    {
        Jws<Claims> claims = Jwts.parser()
            .verifyWith(getSignInKey())
            .build()
            .parseSignedClaims(token);
        return claims.getPayload();
    }

    private SecretKey getSignInKey()
    {
        return Keys.hmacShaKeyFor(
            secretKey.getBytes(StandardCharsets.UTF_8)
        );
    }
}
