package com.apointy.booking_service;

import com.apointy.booking_service.dtos.OutboxEventDto;
import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.models.OutboxEvent;
import com.apointy.booking_service.repositories.OutboxEventRepository;
import com.apointy.booking_service.request.AppointmentNotificationUpdate;
import com.apointy.booking_service.service.OutboxEventService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OutboxRetryTest extends AbstractIntegrationTest {

    @Autowired OutboxEventService outboxEventService;
    @Autowired OutboxEventRepository outboxEventRepository;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean RabbitTemplate rabbitTemplate;

    @BeforeEach
    void setUp() {
        outboxEventRepository.deleteAll();
    }

    @Test
    void brokerDown_keepsPending_thenSendsWhenBrokerIsBack() throws Exception {
        doThrow(new RuntimeException("broker down"))
                .when(rabbitTemplate)
                .convertAndSend(anyString(), anyString(), any(Object.class), any(MessagePostProcessor.class));

        String payload = objectMapper.writeValueAsString(new AppointmentNotificationUpdate(
                7L, AppointmentStatus.CONFIRMED, "Cut", LocalDate.now()));

        OutboxEvent event = outboxEventService.createOutboxEvent(new OutboxEventDto(
                OutboxEventStatus.PENDING, "notification.email.appointment.created", payload));

        outboxEventService.sendPendingEvents();

        OutboxEvent afterFail = outboxEventRepository.findById(event.getId()).orElseThrow();
        assertThat(afterFail.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(afterFail.getTries()).isGreaterThanOrEqualTo(1);
        assertThat(afterFail.getNextAttemptAt()).isAfter(LocalDateTime.now());

        reset(rabbitTemplate);
        afterFail.setNextAttemptAt(LocalDateTime.now());
        outboxEventRepository.save(afterFail);
        outboxEventService.sendPendingEvents();

        OutboxEvent afterRetry = outboxEventRepository.findById(event.getId()).orElseThrow();
        assertThat(afterRetry.getStatus()).isEqualTo(OutboxEventStatus.SENT);
        verify(rabbitTemplate, atLeastOnce()).convertAndSend(
                eq("notificationExchange"),
                eq("notification.email.appointment.created"),
                any(Object.class),
                any(MessagePostProcessor.class));
    }
}
