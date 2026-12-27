package com.apointy.booking_service.repositories;

import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.models.OutboxEvent;

import jakarta.transaction.Transactional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent
, Long> {
    List<OutboxEvent> findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                OutboxEventStatus status, LocalDateTime now);

}
