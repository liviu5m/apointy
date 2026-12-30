package com.apointy.booking_service;

import com.apointy.booking_service.enums.AppointmentStatus;
import com.apointy.booking_service.enums.PaymentStatus;
import com.apointy.booking_service.enums.ServiceDuration;
import com.apointy.booking_service.models.Appointment;
import com.apointy.booking_service.models.Payment;
import com.apointy.booking_service.models.Service;
import com.apointy.booking_service.models.ServiceCategory;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.repositories.OutboxEventRepository;
import com.apointy.booking_service.repositories.PaymentRepository;
import com.apointy.booking_service.repositories.ServiceCategoryRepository;
import com.apointy.booking_service.repositories.ServiceRepository;
import com.apointy.booking_service.repositories.StripeEventRepository;
import com.apointy.booking_service.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PaymentWebhookTest extends AbstractIntegrationTest {

    @Autowired PaymentService paymentService;
    @Autowired AppointmentRepository appointmentRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired StripeEventRepository stripeEventRepository;
    @Autowired OutboxEventRepository outboxEventRepository;
    @Autowired ServiceRepository serviceRepository;
    @Autowired ServiceCategoryRepository categoryRepository;

    private Appointment appointment;
    private Payment payment;

    @BeforeEach
    void setUp() {
        outboxEventRepository.deleteAll();
        stripeEventRepository.deleteAll();
        paymentRepository.deleteAll();
        appointmentRepository.deleteAll();
        serviceRepository.deleteAll();
        categoryRepository.deleteAll();

        ServiceCategory category = categoryRepository.save(new ServiceCategory("Hair"));
        Service service = serviceRepository.save(new Service(1L, "Cut", ServiceDuration.MIN_30, 50.0,
                category, "desc", true, LocalTime.of(9, 0), LocalTime.of(17, 0), 10));

        appointment = new Appointment(service, 7L, LocalDate.now().plusDays(4), LocalTime.of(10, 0),
                "note", AppointmentStatus.PENDING_PAYMENT);
        appointment = appointmentRepository.save(appointment);

        payment = new Payment();
        payment.setAppointment(appointment);
        payment.setProviderId("pi_test_1");
        payment.setAmount(5000L);
        payment.setStatus(PaymentStatus.PENDING);
        payment = paymentRepository.save(payment);
    }

    @Test
    void successEventTwice_confirmsOnceAndIgnoresDuplicate() {
        paymentService.handleEvent("evt_1", "payment_intent.succeeded", "pi_test_1");
        paymentService.handleEvent("evt_1", "payment_intent.succeeded", "pi_test_1");

        Payment savedPayment = paymentRepository.findById(payment.getId()).orElseThrow();
        Appointment savedAppointment = appointmentRepository.findById(appointment.getId()).orElseThrow();

        assertThat(savedPayment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(savedAppointment.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(stripeEventRepository.count()).isEqualTo(1);
        assertThat(outboxEventRepository.count()).isEqualTo(1);
    }
}
