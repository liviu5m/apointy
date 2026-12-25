package com.apointy.booking_service.repositories;

import com.apointy.booking_service.models.BusinessHoliday;
import com.apointy.booking_service.models.IdempotencyKey;

import jakarta.transaction.Transactional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, Long> {
    Optional<IdempotencyKey> findByKey(String key);
    @Transactional
    void deleteByCreatedAtBefore(LocalDateTime time);

}
