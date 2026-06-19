package com.coldtrack.modules.identityaccess.domain;

import java.util.Optional;

public interface UserAccountRepository {

    Optional<UserAccount> findByEmail(String email);
}
