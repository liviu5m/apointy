package com.apointy.booking_service.service;
 
import com.apointy.booking_service.repositories.IdempotencyKeyRepository;
import jakarta.transaction.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
 
import java.time.LocalDateTime;
 
@Service
public class IdempotencyKeyCleanupService {
 
    private final IdempotencyKeyRepository idempotencyKeyRepository;
 
    public IdempotencyKeyCleanupService(IdempotencyKeyRepository idempotencyKeyRepository) {
        this.idempotencyKeyRepository = idempotencyKeyRepository;
    }
 
    @Scheduled(fixedRate = 3_600_000) 
    @Transactional
    public void deleteOldKeys() {
        idempotencyKeyRepository.deleteByCreatedAtBefore(LocalDateTime.now().minusHours(24));
    }
}
