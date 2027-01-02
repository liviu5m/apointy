package com.apointy.auth_service.models;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class RefreshToken{

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false)
    private String tokenHash;
    
    @Column(nullable = false)
    private UUID familyId;

    private LocalDateTime revokedAt;
    @Column(nullable = false)
    private LocalDateTime expiresAt;



    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private LocalDateTime createdAt;

    public RefreshToken(String tokenHash, UUID familyId, LocalDateTime expiresAt, User user) {
      this.tokenHash = tokenHash;
      this.familyId = familyId;
      this.expiresAt = expiresAt;
      this.user = user;
    }

}
