package com.apointy.booking_service.dtos;

import com.apointy.booking_service.enums.OutboxEventStatus;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class OutboxEventDto {
  private OutboxEventStatus status;
  private String type;
  private String payload;
}
