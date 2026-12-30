package com.apointy.booking_service.repositories;

import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.models.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

@Query("SELECT a FROM Appointment a LEFT JOIN FETCH a.service WHERE a.userId = :userId ORDER BY a.date DESC, a.time ASC, a.status")
    List<Appointment> findAppointmentsByUserId(@Param("userId") Long userId);

    @Query("SELECT a FROM Appointment a LEFT JOIN FETCH a.service WHERE a.service.userId = :userId AND (:status IS NULL OR a.status = :status) ORDER BY a.date DESC, a.time ASC, a.status")
    List<Appointment> getAppointmentByOwnerId(@Param("userId") Long userId, @Param("status") AppointmentStatus status);
    @Query("SELECT a FROM Appointment a LEFT JOIN FETCH a.service WHERE a.service.id = :serviceId AND a.date = :date AND a.status NOT IN (CANCELLED, EXPIRED) ORDER BY a.time ASC")
    List<Appointment> findAppointmentsByServiceIdAndDate(@Param("serviceId") Long serviceId, @Param("date") LocalDate date);

    @Query("SELECT a FROM Appointment a WHERE (a.status = PENDING OR a.status = CONFIRMED) AND " +
            "(a.date < :currentDate OR (a.date = :currentDate AND a.time < :currentTime))")
    List<Appointment> findExpiredAppointments(
            @Param("currentDate") LocalDate currentDate,
            @Param("currentTime") LocalTime currentTime
    );

    @Query("SELECT COUNT(a) + 1 FROM Appointment a " +
            "WHERE a.date = :date " +
            "AND a.status = :status " +
            "AND a.time < :time " +
            "AND a.service.id = :serviceId")
    int getQueuePosition(@Param("date") LocalDate date, @Param("serviceId") Long serviceId, @Param("time") LocalTime time, @Param("status") AppointmentStatus status);

    @Query("SELECT a FROM Appointment a WHERE a.date = :date " +
            "AND a.status = :status " +
            "AND a.reminderSent = false " +
            "AND a.time BETWEEN :startTime AND :endTime")
    List<Appointment> findAppointmentsNeedingReminder(
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("status") AppointmentStatus status
    );


    @Query(value = """
            WITH svc AS (
                SELECT id, name, start_time, end_time, break_time,
                      CASE duration WHEN 'MIN_15' THEN 15 WHEN 'MIN_30' THEN 30 WHEN 'MIN_45' THEN 45
                                    WHEN 'HOUR_1' THEN 60 WHEN 'HOUR_1_5' THEN 90 WHEN 'HOUR_2' THEN 120 END AS mins
                FROM booking_service.service
                WHERE available = true AND (CAST(:serviceId AS bigint) IS NULL OR id = CAST(:serviceId AS bigint))
            ),
            grid AS (
                SELECT svc.id, svc.name, d::date AS day, t AS slot,
                      ROW_NUMBER() OVER (PARTITION BY svc.id ORDER BY d, t) AS rn
                FROM svc
                CROSS JOIN generate_series(CAST(:fromDate AS timestamp), CAST(:toDate AS timestamp), interval '1 day') d
                CROSS JOIN LATERAL generate_series(
                    d::date + svc.start_time,
                    d::date + svc.end_time - make_interval(mins => svc.mins),
                    make_interval(mins => svc.mins + svc.break_time)
                ) t
                WHERE t::time >= CAST(:fromTime AS time)
                  AND t::time <= CAST(:toTime AS time)
                  AND (d::date > :today OR (d::date = :today AND t::time > CAST(:now AS time)))
                  AND NOT EXISTS (
                      SELECT 1 FROM booking_service.appointment a
                      WHERE a.service_id = svc.id AND a.date = d::date
                        AND a.status NOT IN ('CANCELLED', 'EXPIRED')
                        AND t < d::date + a.time + make_interval(mins => svc.mins + svc.break_time)
                        AND d::date + a.time < t + make_interval(mins => svc.mins)
                  )
            )
            SELECT id, name, to_char(day, 'YYYY-MM-DD'), to_char(slot, 'HH24:MI')
            FROM grid
            WHERE CAST(:serviceId AS bigint) IS NOT NULL OR rn = 1
            ORDER BY day, slot, id
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findFreeSlots(@Param("serviceId") Long serviceId,
                                @Param("fromDate") LocalDate fromDate,
                                @Param("toDate") LocalDate toDate,
                                @Param("fromTime") LocalTime fromTime,
                                @Param("toTime") LocalTime toTime,
                                @Param("today") LocalDate today,
                                @Param("now") LocalTime now,
                                @Param("limit") int limit);
}
