package com.apointy.booking_service.service;

import com.apointy.booking_service.dtos.OutboxEventDto;
import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.models.Appointment;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.request.AppointmentReminderRequest;
import com.apointy.booking_service.responses.AppointmentResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.transaction.Transactional;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class ReminderService {

    private final AppointmentRepository appointmentRepository;
    private final OutboxEventService outboxEventService;
    private final ObjectMapper objectMapper;

    public ReminderService(AppointmentRepository appointmentRepository, OutboxEventService outboxEventService, ObjectMapper objectMapper) {
        this.appointmentRepository = appointmentRepository;
        this.outboxEventService = outboxEventService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void sendReminders() {
        LocalTime windowStart = LocalTime.now();
        LocalTime windowEnd = LocalTime.now().plusMinutes(60);

        List<Appointment> toNotify = appointmentRepository.findAppointmentsNeedingReminder(
                LocalDate.now(), windowStart, windowEnd, AppointmentStatus.CONFIRMED
        );

        for (Appointment appt : toNotify) {
            try {
                AppointmentReminderRequest request = new AppointmentReminderRequest(appt.getUserId(), appt.getService().getName(), appt.getDate(), appt.getTime(), appt.getNotes());
                // rabbitTemplate.convertAndSend("notificationExchange", "notification.sms.appointment.reminder", request);

                String payload;
                try {
                    payload = objectMapper.writeValueAsString(request);
                } catch (JsonProcessingException e) {
                    throw new IllegalStateException("Cannot serialise appointment notification", e);
                }
                OutboxEventDto dto = new OutboxEventDto(OutboxEventStatus.PENDING,"notification.sms.appointment.reminder", payload);
                outboxEventService.createOutboxEvent(dto);
                appt.setReminderSent(true);
                appointmentRepository.save(appt);
            } catch (Exception e) {
                System.out.println(e.getMessage());
            }
        }
    }

}
