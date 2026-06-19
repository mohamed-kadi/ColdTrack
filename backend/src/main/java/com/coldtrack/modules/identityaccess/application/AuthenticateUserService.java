package com.coldtrack.modules.identityaccess.application;

import com.coldtrack.modules.identityaccess.domain.UserAccount;
import com.coldtrack.modules.identityaccess.domain.UserAccountRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthenticateUserService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;

    public AuthenticateUserService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            TokenIssuer tokenIssuer) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;
    }

    public LoginResult login(String email, String password) {
        UserAccount userAccount = userAccountRepository.findByEmail(email.trim().toLowerCase())
                .filter(UserAccount::active)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(password, userAccount.passwordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        return new LoginResult(
                tokenIssuer.issue(userAccount),
                userAccount.id(),
                userAccount.tenantId(),
                userAccount.email());
    }
}
