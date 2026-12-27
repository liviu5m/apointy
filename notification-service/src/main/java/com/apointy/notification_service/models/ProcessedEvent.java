package com.apointy.notification_service.models;
 
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;
 
import java.time.LocalDateTime;
 
@Entity
@Table(name = "processed_event")
@Data
@NoArgsConstructor
public class ProcessedEvent {
 
    @Id
    private Long eventId;
 
    private LocalDateTime processedAt;
}
