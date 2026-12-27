package com.apointy.notification_service.services;

import com.apointy.notification_service.configs.RabbitMQConfig;
import com.apointy.notification_service.models.ProcessedEvent;
import com.apointy.notification_service.repositories.ProcessedEventRepository;
import com.apointy.notification_service.request.AppointmentNotificationUpdate;
import com.apointy.notification_service.request.AppointmentReminderRequest;
import com.apointy.notification_service.request.VerificationNotificationRequest;

import java.time.LocalDateTime;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private final BrevoEmailService emailService;
    private final ProcessedEventRepository processedEventRepository;

    public NotificationService(BrevoEmailService emailService, ProcessedEventRepository processedEventRepository) {
        this.emailService = emailService;
        this.processedEventRepository = processedEventRepository;
    }

    @RabbitListener(queues = "appointmentQueue")
    public void handleEmailAppointment(AppointmentNotificationUpdate request,@Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey,@Header(value = "outbox-id", required = false) String outboxId) {

        if (isDuplicate(outboxId)) return;
        if (routingKey.equals(RabbitMQConfig.STATUS_UPDATE_RK))
            emailService.sendUpdateEmailNotification(request);
        else if (routingKey.equals(RabbitMQConfig.APPOINTMENT_CREATED_RK))
            emailService.sendCreationEmailNotification(request);
        markProcessed(outboxId);
    }

    @RabbitListener(queues = "userQueue")
    public void handleEmailUser(VerificationNotificationRequest request, @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        System.out.println(routingKey);
        if(routingKey.equals(RabbitMQConfig.ACCOUNT_VERIFICATION_RK)) emailService.sendUserAccountEmailVerificationNotification(request);
        else if(routingKey.equals(RabbitMQConfig.PASSWORD_VERIFICATION_RK)) emailService.sendUserPasswordEmailVerificationNotification(request);
    }


    @RabbitListener(queues = "reminderQueue")
    public void handleAppointmentQueue(AppointmentReminderRequest request,
    @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey,
    @Header(value = "outbox-id", required = false) String outboxId) {

      if (isDuplicate(outboxId)) return;

      if (routingKey.equals(RabbitMQConfig.APPOINTMENT_REMINDER_RK))
          emailService.sendAppointmentReminder(request);

      markProcessed(outboxId);
    }
    
    private boolean isDuplicate(String outboxId) {
        if (outboxId == null) return false;
        return processedEventRepository.existsById(Long.valueOf(outboxId));
    }
 
    private void markProcessed(String outboxId) {
        if (outboxId == null) return;
        ProcessedEvent row = new ProcessedEvent();
        row.setEventId(Long.valueOf(outboxId));
        row.setProcessedAt(LocalDateTime.now());
        processedEventRepository.save(row);
    }
}
