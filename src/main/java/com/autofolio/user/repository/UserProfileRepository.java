package com.autofolio.user.repository;

import com.autofolio.user.domain.UserProfile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositório dos perfis de usuário.
 */
@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    /**
     * Busca o perfil pelo id do usuário dono.
     */
    Optional<UserProfile> findByUserId(UUID userId);
}
