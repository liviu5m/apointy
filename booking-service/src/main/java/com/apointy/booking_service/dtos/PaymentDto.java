package com.apointy.booking_service.dtos;

import com.apointy.booking_service.enums.PaymentStatus;
import com.apointy.booking_service.models.Appointment;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PaymentDto {
  private Appointment appointment;
  private String providerId;
  private Long amount;
  private PaymentStatus status;
}
