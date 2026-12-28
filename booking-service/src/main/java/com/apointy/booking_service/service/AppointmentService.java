package com.apointy.booking_service.service;

import com.apointy.booking_service.clients.UserClient;
import com.apointy.booking_service.dtos.*;
import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.OutboxEventStatus;
import com.apointy.booking_service.handlers.GlobalExceptionHandler.IdempotencyConflictException;
import com.apointy.booking_service.models.Appointment;
import com.apointy.booking_service.models.IdempotencyKey;
import com.apointy.booking_service.models.Payment;
import com.apointy.booking_service.models.Service;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.repositories.IdempotencyKeyRepository;
import com.apointy.booking_service.repositories.PaymentRepository;
import com.apointy.booking_service.request.AppointmentNotificationUpdate;
import com.apointy.booking_service.responses.AppointmentResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.transaction.Transactional;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final ServiceService serviceService;
    private final UserClient userClient;
    private final OutboxEventService outboxEventService;
    private final ObjectMapper objectMapper;
    private final PaymentService paymentService;

    public AppointmentService(AppointmentRepository appointmentRepository, ServiceService serviceService, UserClient userClient, IdempotencyKeyRepository idempotencyKeyRepository, OutboxEventService outboxEventService, ObjectMapper objectMapper, PaymentService paymentService) {
        this.appointmentRepository = appointmentRepository;
        this.serviceService = serviceService;
        this.userClient = userClient;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.outboxEventService = outboxEventService;
        this.objectMapper = objectMapper;
        this.paymentService= paymentService;
    }
    @Transactional
    public CreateAppointmentResponse createAppointment(AppointmentDto appointmentDto, Long userId, String idempotencyKey) {
      String hash = requestHash(appointmentDto);
      if (idempotencyKey != null && !idempotencyKey.isBlank()) {
        Optional<IdempotencyKey> found = idempotencyKeyRepository.findByKey(idempotencyKey);
 
        if (found.isPresent()) {
            IdempotencyKey row = found.get();
 
            if (!row.getUserId().equals(userId) || !row.getRequestHash().equals(hash)) {
                throw new IdempotencyConflictException("Idempotency-Key was used with a different request.");
            }
             
            Appointment existing = appointmentRepository.findById(Long.valueOf(row.getResponseBody()))
                    .orElseThrow(() -> new RuntimeException("Appointment not found"));
            Payment payment = paymentService.findByAppointmentId(existing.getId()); 
            return paymentService.buildResponse(existing, payment);
        }
    }
        Service service = serviceService.getServiceById(appointmentDto.getServiceId());
        Appointment appointment = new Appointment(service,userId, appointmentDto.getDate(), appointmentDto.getTime(), appointmentDto.getNotes(), AppointmentStatus.PENDING_PAYMENT);
        AppointmentNotificationUpdate notification = new AppointmentNotificationUpdate(appointment.getUserId(), appointment.getStatus(), appointment.getService().getName(), appointment.getDate());
        appointmentRepository.save(appointment);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyKey row = new IdempotencyKey();
            row.setUserId(userId);
            row.setKey(idempotencyKey);
            row.setRequestHash(hash);
            row.setResponseStatus(200);
            row.setResponseBody(String.valueOf(appointment.getId())); 
            idempotencyKeyRepository.save(row);
        }
        // rabbitTemplate.convertAndSend("notificationExchange", "notification.email.appointment.created", notification);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(notification);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise appointment notification", e);
        }
        OutboxEventDto dto = new OutboxEventDto(OutboxEventStatus.PENDING,"notification.email.appointment.created", payload);
        outboxEventService.createOutboxEvent(dto);

        return paymentService.startPayment(appointment);
    }

    public List<Appointment> findAppointmentsByUserId(Long userId) {
        List<Appointment> appointments = appointmentRepository.findAppointmentsByUserId(userId);
        return appointments;
    }

    public List<AppointmentResponse> getAppointmentByOwnerId(Long userId, String status) throws IOException, GeneralSecurityException {
        List<Appointment> appointments = appointmentRepository.getAppointmentByOwnerId(userId, status.equals("all") ? null : AppointmentStatus.valueOf(status.toUpperCase()));
        Set<Long> targetIds = appointments.stream()
                .map(Appointment::getUserId)
                .collect(Collectors.toSet());
        List<UserDto> users = getAllUserDetails(targetIds);
        Map<Long, UserDto> userMap = users.stream()
                .collect(Collectors.toMap(UserDto::getId, user -> user));
        return appointments.stream().map(appointment -> {
            UserDto user = userMap.get(appointment.getUserId());
            AppointmentResponse response = new AppointmentResponse(
                    appointment.getId(),
                    appointment.getService(),
                    appointment.getDate(),
                    appointment.getTime(),
                    appointment.getNotes(),
                    appointment.getStatus(),
                    appointment.getCreatedAt(),
                    user
            );
            return response;
        }).toList();
    }

    public List<Appointment> findAppointmentsByServiceIdAndDate(Long serviceId, LocalDate date) {
        List<Appointment> appointments = appointmentRepository.findAppointmentsByServiceIdAndDate(serviceId, date);
        return appointments;
    }
    @Transactional
    public Appointment updateAppointment(Long id, AppointmentStatusDto appointmentStatusDto) throws IOException {
        Appointment appointment = appointmentRepository.findById(id).orElseThrow(() -> new RuntimeException("Appointment not found"));
        appointment.setStatus(AppointmentStatus.valueOf(appointmentStatusDto.getStatus().toUpperCase()));
        AppointmentNotificationUpdate notification = new AppointmentNotificationUpdate(appointment.getUserId(), appointment.getStatus(), appointment.getService().getName(), appointment.getDate());
        appointmentRepository.save(appointment);
        // rabbitTemplate.convertAndSend("notificationExchange", "notification.email.appointment.updated", notification);

        String payload;
        try {
            payload = objectMapper.writeValueAsString(notification);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise appointment notification", e);
        }
        OutboxEventDto dto = new OutboxEventDto(OutboxEventStatus.PENDING,"notification.email.appointment.updated", payload);
        outboxEventService.createOutboxEvent(dto);

        return appointment;
    }

    public UserDto getUserDetails(Long userId) {
        UserDto userDto = userClient.getUserById(userId);
        return userDto;
    }

    public List<UserDto> getAllUserDetails(Set<Long> ids) {
        List<UserDto> users = userClient.getAllUsersById(ids);
        return users;
    }
    @Transactional
    @Scheduled(fixedRate = 3600000)
    public void processPastAppointments() {
        LocalDateTime now = LocalDateTime.now();
        List<Appointment> appointments = appointmentRepository.findExpiredAppointments(LocalDate.now(), LocalTime.now());

        for (Appointment appt : appointments) {
            appt.setStatus(AppointmentStatus.EXPIRED);
            appointmentRepository.save(appt);
        }
    }

    public int getQueuePosition(Long id) {
        Appointment appointment = appointmentRepository.findById(id).orElseThrow(() -> new RuntimeException("Appointment not found"));
        int pos = appointmentRepository.getQueuePosition(appointment.getDate(), appointment.getService().getId(), appointment.getTime(), AppointmentStatus.CONFIRMED);
        return pos;
    }
    private String requestHash(AppointmentDto dto) {
        String raw = dto.getServiceId() + "|" + dto.getDate() + "|" + dto.getTime()
                + "|" + (dto.getNotes() == null ? "" : dto.getNotes().trim());
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

  public CreateAppointmentResponse getPaymentForAppointment(Long appointmentId, Long userId) {
      return paymentService.getPaymentForAppointment(appointmentId, userId);
  }
}
