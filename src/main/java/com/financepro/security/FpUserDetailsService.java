package com.financepro.security;

import com.financepro.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads a user by email from the existing `users` table. */
@Service
@RequiredArgsConstructor
public class FpUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return users.findByEmail(email.trim())
                .map(FpUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("No user " + email));
    }
}
