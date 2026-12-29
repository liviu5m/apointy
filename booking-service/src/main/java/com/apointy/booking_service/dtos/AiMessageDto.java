package com.apointy.booking_service.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
public class AiMessageDto{

    @NotNull(message = "Message is required")
    private String message;

}
