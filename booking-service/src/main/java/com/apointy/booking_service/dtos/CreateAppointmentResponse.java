
package com.apointy.booking_service.dtos;
 
import com.apointy.booking_service.enums.AppointmentStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
 
@Data
@AllArgsConstructor
public class CreateAppointmentResponse {
    private Long appointmentId;
    private String clientSecret;   // null when payment is not needed anymore
    private Long amount;           // in bani / cents
    private AppointmentStatus status;
}
