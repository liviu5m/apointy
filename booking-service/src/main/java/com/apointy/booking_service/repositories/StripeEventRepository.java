package com.apointy.booking_service.repositories;
 
import com.apointy.booking_service.models.StripeEvent;
import org.springframework.data.jpa.repository.JpaRepository;
 
public interface StripeEventRepository extends JpaRepository<StripeEvent, String> {
}
