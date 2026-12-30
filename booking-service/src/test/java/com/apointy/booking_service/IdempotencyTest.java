package com.apointy.booking_service;

import com.apointy.booking_service.dtos.AppointmentDto;
import com.apointy.booking_service.dtos.CreateAppointmentResponse;
import com.apointy.booking_service.enums.ServiceDuration;
import com.apointy.booking_service.handlers.GlobalExceptionHandler;
import com.apointy.booking_service.models.Appointment;
import com.apointy.booking_service.models.Service;
import com.apointy.booking_service.models.ServiceCategory;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.repositories.IdempotencyKeyRepository;
import com.apointy.booking_service.repositories.OutboxEventRepository;
import com.apointy.booking_service.repositories.PaymentRepository;
import com.apointy.booking_service.repositories.ServiceCategoryRepository;
import com.apointy.booking_service.repositories.ServiceRepository;
import com.apointy.booking_service.service.AppointmentService;
import com.apointy.booking_service.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class IdempotencyTest extends AbstractIntegrationTest {

    @Autowired AppointmentService appointmentService;
    @Autowired AppointmentRepository appointmentRepository;
    @Autowired IdempotencyKeyRepository idempotencyKeyRepository;
    @Autowired OutboxEventRepository outboxEventRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired ServiceRepository serviceRepository;
    @Autowired ServiceCategoryRepository categoryRepository;

    @MockitoBean PaymentService paymentService;

    private Service service;

    @BeforeEach
    void setUp() {
        outboxEventRepository.deleteAll();
        idempotencyKeyRepository.deleteAll();
        paymentRepository.deleteAll();
        appointmentRepository.deleteAll();
        serviceRepository.deleteAll();
        categoryRepository.deleteAll();

        ServiceCategory category = categoryRepository.save(new ServiceCategory("Hair"));
        service = serviceRepository.save(new Service(1L, "Cut", ServiceDuration.MIN_30, 50.0,
                category, "desc", true, LocalTime.of(9, 0), LocalTime.of(17, 0), 10));

        when(paymentService.startPayment(any())).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            return new CreateAppointmentResponse(a.getId(), "secret", 5000L, a.getStatus());
        });
        when(paymentService.findByAppointmentId(any())).thenReturn(null);
        when(paymentService.buildResponse(any(), any())).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            return new CreateAppointmentResponse(a.getId(), null, 5000L, a.getStatus());
        });
    }

    @Test
    void sameKeyTwice_returnsSameBookingAndCreatesOneRow() {
        AppointmentDto dto = dto(LocalTime.of(10, 0));

        CreateAppointmentResponse first = appointmentService.createAppointment(dto, 7L, "key-1");
        CreateAppointmentResponse second = appointmentService.createAppointment(dto, 7L, "key-1");

        assertThat(second.getAppointmentId()).isEqualTo(first.getAppointmentId());
        assertThat(appointmentRepository.count()).isEqualTo(1);
        assertThat(idempotencyKeyRepository.count()).isEqualTo(1);
        verify(paymentService, times(1)).startPayment(any());
    }

    @Test
    void sameKeyWithDifferentBody_throwsConflict() {
        appointmentService.createAppointment(dto(LocalTime.of(10, 0)), 7L, "key-2");

        assertThatThrownBy(() -> appointmentService.createAppointment(dto(LocalTime.of(11, 0)), 7L, "key-2"))
                .isInstanceOf(GlobalExceptionHandler.IdempotencyConflictException.class);
        assertThat(appointmentRepository.count()).isEqualTo(1);
    }

    private AppointmentDto dto(LocalTime time) {
        AppointmentDto dto = new AppointmentDto();
        ReflectionTestUtils.setField(dto, "serviceId", service.getId());
        ReflectionTestUtils.setField(dto, "date", LocalDate.now().plusDays(3));
        ReflectionTestUtils.setField(dto, "time", time);
        ReflectionTestUtils.setField(dto, "notes", "note");
        return dto;
    }
}
