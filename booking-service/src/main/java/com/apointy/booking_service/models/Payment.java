package com.apointy.booking_service.models;
 
import com.apointy.booking_service.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
 
import java.time.LocalDateTime;
 
@Entity
@Table(name = "payment")
@Data
@NoArgsConstructor
public class Payment {
 
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
 
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;
 
    @Column(name = "provider_id")
    private String providerId;
 
    @Column(nullable = false)
    private Long amount;
 
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;
 
    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
