package com.apointy.booking_service.service;

import com.apointy.booking_service.dtos.OutboxEventDto;
import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.models.OutboxEvent;
import com.apointy.booking_service.repositories.OutboxEventRepository;
import com.apointy.booking_service.request.AppointmentNotificationUpdate;
import com.apointy.booking_service.request.AppointmentReminderRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@AllArgsConstructor
public class OutboxEventService{

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedRate = 1000)
    @Transactional
    public void sendPendingEvents() {

        List<OutboxEvent> toNotify = outboxEventRepository.findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                    OutboxEventStatus.PENDING, LocalDateTime.now());
        for (OutboxEvent event : toNotify) {
            Object body;
            try {
                body = switch (event.getType()) {
                    case "notification.email.appointment.created",
                        "notification.email.appointment.updated" ->
                            objectMapper.readValue(event.getPayload(), AppointmentNotificationUpdate.class);
                    case "notification.sms.appointment.reminder" ->
                            objectMapper.readValue(event.getPayload(), AppointmentReminderRequest.class);
                    default -> throw new IllegalStateException("Unknown outbox type: " + event.getType());
                };
            } catch (Exception e) {
                event.setStatus(OutboxEventStatus.FAILED);
                outboxEventRepository.save(event);
                System.out.println(e.getMessage());
                continue;
            }
        
            try {
                rabbitTemplate.convertAndSend("notificationExchange", event.getType(), body, message -> {
                    message.getMessageProperties().setHeader("outbox-id", String.valueOf(event.getId()));
                    return message;
                });
                event.setStatus(OutboxEventStatus.SENT);
            } catch (Exception e) {
                event.setTries(event.getTries() + 1);
                long delay = Math.min(300, 1L << Math.min(event.getTries(), 20));
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delay));
                System.out.println(e.getMessage());
        }
        outboxEventRepository.save(event);
        }
    }

    public OutboxEvent createOutboxEvent(OutboxEventDto dto) {
      OutboxEvent event = new OutboxEvent();
      event.setPayload(dto.getPayload());
      event.setStatus(dto.getStatus());
      event.setType(dto.getType());
      event.setNextAttemptAt(LocalDateTime.now());
      outboxEventRepository.save(event);
      return event;
    }

}
