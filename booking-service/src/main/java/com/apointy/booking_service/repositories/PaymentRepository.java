package com.apointy.booking_service.repositories;
 
import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.PaymentStatus;
import com.apointy.booking_service.models.Payment;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
 
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query("select p from Payment p join fetch p.appointment where p.providerId = :providerId")
    Optional<Payment> findByProviderIdWithAppointment(@Param("providerId") String providerId);
 
    Optional<Payment> findFirstByAppointmentIdOrderByIdDesc(Long appointmentId);
 
    @Query("select p from Payment p join fetch p.appointment a " +
            "where p.status = :paymentStatus and a.status = :appointmentStatus and p.createdAt < :cutoff")
    List<Payment> findStalePending(@Param("paymentStatus") PaymentStatus paymentStatus,
                                   @Param("appointmentStatus") AppointmentStatus appointmentStatus,
                                   @Param("cutoff") LocalDateTime cutoff);
}
