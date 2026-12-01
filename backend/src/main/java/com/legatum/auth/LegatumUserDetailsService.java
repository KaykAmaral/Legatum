package com.legatum.auth;

import java.util.UUID;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
class LegatumUserDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    LegatumUserDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var separator = username.indexOf('|');
        if (separator < 1 || separator == username.length() - 1) {
            throw new UsernameNotFoundException("Credenciais inválidas");
        }

        try {
            var sessionId = UUID.fromString(username.substring(0, separator));
            var email = username.substring(separator + 1);
            return users.findActiveAccount(sessionId, email)
                    .map(UserAccount::toPrincipal)
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas"));
        } catch (IllegalArgumentException exception) {
            throw new UsernameNotFoundException("Credenciais inválidas", exception);
        }
    }
}
