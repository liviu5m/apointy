package com.apointy.auth_service.repositories;

import com.apointy.auth_service.models.RefreshToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;


@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken,Long> {

  Optional<RefreshToken> findByTokenHash(String tokenHash);
  Optional<RefreshToken> findByTokenHashAndRevokedAtIsNull(String tokenHash);
  List<RefreshToken> findByUserIdAndRevokedAtIsNull(Long userId);
  List<RefreshToken> findByFamilyIdAndRevokedAtIsNull(UUID familyId);

  @Modifying
  @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :cutoff")
  int deleteByExpiresAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
