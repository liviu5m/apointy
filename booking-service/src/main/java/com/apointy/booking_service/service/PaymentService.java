package com.apointy.booking_service.service;
 
import com.apointy.booking_service.dtos.CreateAppointmentResponse;
import com.apointy.booking_service.dtos.OutboxEventDto;
import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.enums.PaymentStatus;
import com.apointy.booking_service.models.Appointment;
import com.apointy.booking_service.models.Payment;
import com.apointy.booking_service.models.StripeEvent;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.repositories.PaymentRepository;
import com.apointy.booking_service.repositories.StripeEventRepository;
import com.apointy.booking_service.request.AppointmentNotificationUpdate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
 
 
@Service
@AllArgsConstructor
public class PaymentService{

  private final PaymentRepository paymentRepository;
  private final ServiceService serviceService;
  private final StripeEventRepository stripeEventRepository;
  private final AppointmentRepository appointmentRepository;
  private final OutboxEventService outboxEventService;
  private final ObjectMapper objectMapper;
  private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

  public CreateAppointmentResponse startPayment(Appointment appointment) {
    Long amount = Math.round(serviceService.getServicePrice(appointment.getService().getId())*100);

    PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
      .setAmount(amount)
      .setCurrency("usd")
      .setDescription("Booking: " + appointment.getService().getName())
      .putMetadata("appointmentId", String.valueOf(appointment.getId()))
      .setAutomaticPaymentMethods(
              PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                      .setEnabled(true)
                      .build())
      .build();
    PaymentIntent intent;

    try {
      intent = PaymentIntent.create(params);
    } catch (StripeException e) {
        throw new IllegalStateException("Payment could not be started", e);
    }
    
    Payment payment = new Payment();
    payment.setAppointment(appointment);
    payment.setProviderId(intent.getId());
    payment.setAmount(amount);
    payment.setStatus(PaymentStatus.PENDING);
    paymentRepository.save(payment);

    return new CreateAppointmentResponse(
            appointment.getId(),
            intent.getClientSecret(),
            amount,
            appointment.getStatus());
  }

  public CreateAppointmentResponse buildResponse(Appointment appointment, Payment payment) {
      String clientSecret = null;
  
      if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT
              && payment != null
              && payment.getProviderId() != null) {
          try {
              PaymentIntent intent = PaymentIntent.retrieve(payment.getProviderId());
              String intentStatus = intent.getStatus();
 
              if ("succeeded".equals(intentStatus)) {
                  confirmPayment(payment.getProviderId());
                  appointment.setStatus(AppointmentStatus.CONFIRMED);
              } else if ("canceled".equals(intentStatus)) {
                  failPayment(payment.getProviderId());
                  appointment.setStatus(AppointmentStatus.CANCELLED);
              } else {
                  clientSecret = intent.getClientSecret();
              }
          } catch (StripeException e) {
              throw new IllegalStateException("Could not load payment", e);
          }
      }
  
      Long amount = (payment != null) ? payment.getAmount() : null;
  
      return new CreateAppointmentResponse(
              appointment.getId(),
              clientSecret,
              amount,
              appointment.getStatus());
  }
  public Payment findByAppointmentId(Long id) {
    Payment payment = paymentRepository
    .findFirstByAppointmentIdOrderByIdDesc(id)
    .orElse(null);
    return payment;
  }

  @Transactional
  public void handleEvent(String eventId, String type, String providerId) {
      log.info("handleEvent eventId={} type={} providerId={}", eventId, type, providerId);

      if (stripeEventRepository.existsById(eventId)) {
          log.info("Duplicate event {}, ignored", eventId);
          return;
      }
  
      StripeEvent event = new StripeEvent();
      event.setEventId(eventId);
      event.setProcessedAt(LocalDateTime.now());
      stripeEventRepository.save(event);
  
      if ("payment_intent.succeeded".equals(type)) {
          confirmPayment(providerId);
      } else if ("payment_intent.payment_failed".equals(type)) {
          failPayment(providerId);
      }
  }

  public void confirmPayment(String providerId) {
      Payment payment = paymentRepository.findByProviderIdWithAppointment(providerId).orElse(null);
      if (payment == null
              || payment.getStatus() == PaymentStatus.SUCCEEDED
              || payment.getStatus() == PaymentStatus.REFUNDED) {
          return;
      }
  
      Appointment appointment = payment.getAppointment();

      if (appointment.getStatus() == AppointmentStatus.CANCELLED
              || appointment.getStatus() == AppointmentStatus.EXPIRED) {
          refundPayment(payment);
          return;
      }
  
      payment.setStatus(PaymentStatus.SUCCEEDED);
      paymentRepository.save(payment);
  
      appointment.setStatus(AppointmentStatus.CONFIRMED);
      saveAppointmentAndNotify(appointment);
      log.info("Payment {} confirmed, appointment {} -> CONFIRMED", providerId, appointment.getId());
  }
  
  public void failPayment(String providerId) {
      Payment payment = paymentRepository.findByProviderIdWithAppointment(providerId).orElse(null);
      if (payment == null || payment.getStatus() != PaymentStatus.PENDING) {
          return;
      }
  
      payment.setStatus(PaymentStatus.FAILED);
      paymentRepository.save(payment);
  
      Appointment appointment = payment.getAppointment();
      if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
          appointment.setStatus(AppointmentStatus.CANCELLED);
          saveAppointmentAndNotify(appointment);
          log.info("Payment {} failed, appointment {} -> CANCELLED", providerId, appointment.getId());
      }
  }
  
  private void saveAppointmentAndNotify(Appointment appointment) {
      appointmentRepository.save(appointment);
  
      AppointmentNotificationUpdate notification = new AppointmentNotificationUpdate(
              appointment.getUserId(),
              appointment.getStatus(),
              appointment.getService().getName(),
              appointment.getDate());
  
      String payload;
      try {
          payload = objectMapper.writeValueAsString(notification);
      } catch (JsonProcessingException e) {
          throw new IllegalStateException("Cannot serialise appointment notification", e);
      }
  
      OutboxEventDto dto = new OutboxEventDto(
              OutboxEventStatus.PENDING,
              "notification.email.appointment.updated",
              payload);
      outboxEventService.createOutboxEvent(dto);
  }

  @Scheduled(fixedRate = 60000)
  @Transactional
  public void cancelStalePayments() {
      LocalDateTime cutoff = LocalDateTime.now().minusMinutes(15);
  
      List<Payment> stale = paymentRepository.findStalePending(
              PaymentStatus.PENDING,
              AppointmentStatus.PENDING_PAYMENT,
              cutoff);
  
      for (Payment payment : stale) {
          try {
              PaymentIntent intent = PaymentIntent.retrieve(payment.getProviderId());
  
              if ("succeeded".equals(intent.getStatus())) {
                  confirmPayment(payment.getProviderId());
                  continue;
              }
  
              if (!"canceled".equals(intent.getStatus())) {
                  intent.cancel();
              }
  
              failPayment(payment.getProviderId());
          } catch (StripeException e) {
              log.warn("Could not cancel stale payment {}", payment.getProviderId(), e);
          }
      }
  }

  public CreateAppointmentResponse getPaymentForAppointment(Long appointmentId, Long userId) {
      Appointment appointment = appointmentRepository.findById(appointmentId)
              .orElseThrow(() -> new RuntimeException("Appointment not found"));
  
      if (!appointment.getUserId().equals(userId)) {
          throw new RuntimeException("Not your appointment");
      }
  
      Payment payment = findByAppointmentId(appointmentId);
      return buildResponse(appointment, payment);
  }
  private void refundPayment(Payment payment) {
      try {
          RefundCreateParams params = RefundCreateParams.builder()
                  .setPaymentIntent(payment.getProviderId())
                  .build();
          Refund refund = Refund.create(params);
  
          payment.setStatus(PaymentStatus.REFUNDED);
          paymentRepository.save(payment);
  
          log.warn("Payment {} refunded ({}). Appointment {} was already cancelled.",
                  payment.getProviderId(), refund.getId(), payment.getAppointment().getId());
      } catch (StripeException e) {
          log.error("Refund failed for payment {}", payment.getProviderId(), e);
          throw new IllegalStateException("Refund failed", e);
      }
  }
}

 
