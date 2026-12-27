package com.apointy.booking_service.controllers;
 
import com.apointy.booking_service.service.PaymentService;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.net.Webhook;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
 
@RestController
@RequestMapping("/api/payment")
public class PaymentController {
 
    private final PaymentService paymentService;
    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    @Value("${stripe.webhook-secret}")
    private String webhookSecret;
 
    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }
 
    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String signature) {
 

        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            log.warn("Invalid Stripe signature: {}", e.getMessage());
            return ResponseEntity.badRequest().body("Invalid signature");
        }

        String type = event.getType();
        log.info("webhook called, id={} type={}", event.getId(), type);
        if ("payment_intent.succeeded".equals(type)
                || "payment_intent.payment_failed".equals(type)) {
            PaymentIntent intent = null;
            try {
                intent = (PaymentIntent) event.getDataObjectDeserializer().deserializeUnsafe();
            } catch (EventDataObjectDeserializationException e) {
                log.warn("Could not read PaymentIntent from event {}: {}", event.getId(), e.getMessage());
            }
            if (intent != null) {
                paymentService.handleEvent(event.getId(), type, intent.getId());
            }
        }
 
        return ResponseEntity.ok("received");
    }
}
