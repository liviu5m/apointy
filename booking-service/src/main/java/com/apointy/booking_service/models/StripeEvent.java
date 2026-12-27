package com.apointy.booking_service.models;
 
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
 
import java.time.LocalDateTime;
 
@Entity
@Table(name = "stripe_event")
@Getter
@Setter
public class StripeEvent {
 
    @Id
    @Column(name = "event_id")
    private String eventId;
 
    @Column(name = "processed_at")
    private LocalDateTime processedAt;
}
