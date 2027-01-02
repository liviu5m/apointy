package com.apointy.auth_service.services;


import jakarta.transaction.Transactional;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.apointy.auth_service.repositories.RefreshTokenRepository;

@Service
public class RefreshTokenService {
  
  private final RefreshTokenRepository refreshTokenRepository;

  public RefreshTokenService(RefreshTokenRepository refreshTokenRepository) {
    this.refreshTokenRepository = refreshTokenRepository;
  }

  @Scheduled(cron = "0 0 3 * * *")
  @Transactional
  public void deleteExpiredTokens() {
    refreshTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now().minusDays(7));
  }
}
