package com.apointy.booking_service;

import com.apointy.booking_service.dtos.AppointmentDto;
import com.apointy.booking_service.dtos.CreateAppointmentResponse;
import com.apointy.booking_service.enums.ServiceDuration;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DoubleBookingTest extends AbstractIntegrationTest {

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
    }

    @Test
    void sameSlotTwiceAtTheSameTime_createsOneBooking() throws Exception {
        AppointmentDto dto = new AppointmentDto();
        ReflectionTestUtils.setField(dto, "serviceId", service.getId());
        ReflectionTestUtils.setField(dto, "date", LocalDate.now().plusDays(2));
        ReflectionTestUtils.setField(dto, "time", LocalTime.of(10, 0));
        ReflectionTestUtils.setField(dto, "notes", "note");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Throwable> call = () -> {
            ready.countDown();
            go.await();
            try {
                appointmentService.createAppointment(dto, 7L, null);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(call);
        Future<Throwable> f2 = pool.submit(call);

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();

        List<Throwable> failures = Stream.of(
                f1.get(10, TimeUnit.SECONDS),
                f2.get(10, TimeUnit.SECONDS)
        ).filter(Objects::nonNull).toList();
        pool.shutdownNow();

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(appointmentRepository.count()).isEqualTo(1);
    }
}
