package com.klef.sdp.orderservice.security;

import java.util.Collection;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class JwtUserDetails implements UserDetails
{
    private final String username;
    private final Long userId;
    private final Collection<? extends GrantedAuthority> authorities;

    public JwtUserDetails(
        String username,
        Long userId,
        Collection<? extends GrantedAuthority> authorities
    )
    {
        this.username = username;
        this.userId = userId;
        this.authorities = authorities;
    }

    public Long getUserId()
    {
        return userId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities()
    {
        return authorities;
    }

    @Override
    public String getPassword()
    {
        return null;
    }

    @Override
    public String getUsername()
    {
        return username;
    }
}
