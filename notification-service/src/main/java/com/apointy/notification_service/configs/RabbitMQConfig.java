package com.apointy.notification_service.configs;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String STATUS_UPDATE_RK = "notification.email.appointment.updated";
    public static final String APPOINTMENT_CREATED_RK = "notification.email.appointment.created";
    public static final String ACCOUNT_VERIFICATION_RK = "notification.email.user.account-verification";
    public static final String PASSWORD_VERIFICATION_RK = "notification.email.user.password-verification";
    public static final String APPOINTMENT_REMINDER_RK = "notification.sms.appointment.reminder";

    public static final String DLX = "notificationDLX";
    public static final String DLQ = "deadLetterQueue";
    public static final String DLQ_RK = "dead";

    @Bean
    public Jackson2JsonMessageConverter jsonConverter() {
        return new Jackson2JsonMessageConverter();
    }

    private Queue durableWithDlq(String name) {
        return QueueBuilder.durable(name)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", DLQ_RK)
                .build();
    }

    // --- QUEUES ---
    @Bean public Queue appointmentQueue() { return durableWithDlq("appointmentQueue"); }
    @Bean public Queue userQueue() { return durableWithDlq("userQueue"); }
    @Bean public Queue reminderQueue() { return durableWithDlq("reminderQueue"); }
    @Bean public Queue deadLetterQueue() { return QueueBuilder.durable(DLQ).build(); }

    // --- EXCHANGES ---
    @Bean public TopicExchange exchange() { return new TopicExchange("notificationExchange"); }
    @Bean public DirectExchange deadLetterExchange() { return new DirectExchange(DLX); }

    // --- BINDINGS ---
    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with(DLQ_RK);
    }

    @Bean
    public Binding emailBindingAppointment() {
        return BindingBuilder.bind(appointmentQueue()).to(exchange()).with("notification.email.appointment.#");
    }

    @Bean
    public Binding emailBindingUser() {
        return BindingBuilder.bind(userQueue()).to(exchange()).with("notification.email.user.#");
    }

    @Bean
    public Binding appointmentReminder() {
        return BindingBuilder.bind(reminderQueue()).to(exchange()).with("notification.sms.appointment.#");
    }
}
