package com.coldtrack.modules.identityaccess.infrastructure.persistence;

import com.coldtrack.modules.identityaccess.domain.UserAccount;
import com.coldtrack.modules.identityaccess.domain.UserAccountRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class JpaUserAccountRepository implements UserAccountRepository {

    private final SpringDataUserAccountRepository repository;

    public JpaUserAccountRepository(SpringDataUserAccountRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return repository.findByEmail(email).map(this::toDomain);
    }

    private UserAccount toDomain(UserAccountJpaEntity entity) {
        return new UserAccount(
                entity.getId(),
                entity.getTenantId(),
                entity.getEmail(),
                entity.getPasswordHash(),
                entity.isActive());
    }
}
