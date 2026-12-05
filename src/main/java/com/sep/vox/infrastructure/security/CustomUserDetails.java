package com.sep.vox.infrastructure.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;

import lombok.Builder;

@Builder
public class CustomUserDetails implements UserDetails {
    private UUID id;
    private String email;
    private String password;
    private UUID schoolId;
    private UserStatus status;
    private String preferredLanguage;
    private Collection<? extends GrantedAuthority> authorities;

    private static final String AUTHORITY_ROLE_PREFIX = "ROLE_";

    public static CustomUserDetails createFromUser(User user, UUID schoolId, List<String> roleCodes) {
        List<SimpleGrantedAuthority> authorities = roleCodes.stream()
            .map(role -> new SimpleGrantedAuthority(AUTHORITY_ROLE_PREFIX + role))
            .collect(Collectors.toList());
        
        PreferredLanguage language = user.getPreferredLanguage();
        return CustomUserDetails.builder()
            .id(user.getId())
            .email(user.getEmail().value())
            .password(user.getPasswordHash())
            .schoolId(schoolId)
            .status(user.getStatus())
            .preferredLanguage(language == null ? null : language.code())
            .authorities(authorities)
            .build();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }
    @Override
    public @Nullable String getPassword() {
        return password;
    }
    @Override
    public String getUsername() {
        return email;
    }

    public UUID getId() {
        return id;
    }

    public @Nullable String getPreferredLanguage() {
        return preferredLanguage;
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    @Override
    public boolean isEnabled() {
        return status == UserStatus.ACTIVE;
    }

}
