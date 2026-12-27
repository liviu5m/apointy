package com.apointy.notification_service.repositories;
 
import com.apointy.notification_service.models.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
 
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {
}
