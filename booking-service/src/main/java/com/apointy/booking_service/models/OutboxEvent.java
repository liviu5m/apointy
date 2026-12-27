package com.apointy.booking_service.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Date;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.apointy.booking_service.enums.OutboxEventStatus;

@Entity
@Data
@NoArgsConstructor
public class OutboxEvent{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private OutboxEventStatus status;

    private String type;

    @Column(columnDefinition = "text")
    private String payload;

    private int tries = 0;
    
    private LocalDateTime nextAttemptAt;

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private LocalDateTime createdAt;
}
