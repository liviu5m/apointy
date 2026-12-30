package com.apointy.booking_service.repositories;

import com.apointy.booking_service.models.BusinessHoliday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Repository
public interface BusinessHolidayRepository extends JpaRepository<BusinessHoliday, Long> {
    List<BusinessHoliday> findByServiceId(Long serviceId);

    @Query("""
    SELECT h.id, s.id, s.name, h.reason, h.type, h.date,
           h.startTime, h.endTime, h.daysRecurring
    FROM BusinessHoliday h
    JOIN h.service s
    WHERE (:serviceId IS NULL OR s.id = :serviceId)
      AND (
            (h.date IS NOT NULL AND h.date BETWEEN :from AND :to)
            OR
            (h.daysRecurring IS NOT NULL AND h.daysRecurring <> '')
            OR
            (h.date IS NULL AND h.daysRecurring IS NULL)
          )
      AND (
            (h.startTime IS NULL AND h.endTime IS NULL)
            OR
            (h.startTime < :toTime AND h.endTime > :fromTime)
          )
    ORDER BY h.date ASC, h.startTime ASC
    """)
    List<Object[]> findHolidays(Long serviceId,
                                LocalDate from, LocalDate to,
                                LocalTime fromTime, LocalTime toTime);
}
