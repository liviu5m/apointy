import type { Appointment, AppointmentData } from "@/lib/Types";
import api from "@/lib/client";
import { format } from "date-fns";

export interface CreateAppointmentResponse {
  appointmentId: number;
  clientSecret: string | null;
  amount: number;
  status: string;
}

export async function createAppointmentFunc(
  data: AppointmentData,
  idempotencyKey: string,
): Promise<CreateAppointmentResponse> {
  const response = await api.post(
    "/api/appointment",
    {
      ...data,
      serviceId: data.service?.id,
    },
    {
      headers: { "Idempotency-Key": idempotencyKey },
    },
  );
  return response.data;
}

export async function getAppointmentByUserId() {
  const response = await api.get("/api/appointment");
  return response.data;
}

export async function getAppointmentByOwnerId(status: string) {
  const response = await api.get("/api/appointment/service", {
    params: {
      status,
    },
  });
  return response.data;
}

export async function updateAppointmentFunc(
  appointment: Appointment,
  status: string,
) {
  const response = await api.put(`/api/appointment/${appointment.id}`, {
    ...appointment,
    status,
  });
  return response.data;
}

export async function checkAvailabilityAppointment(
  serviceId: number,
  date: string,
) {
  if (!date) return [];
  const formattedDate = format(date, "yyyy-MM-dd");
  const response = await api.get("/api/appointment/available", {
    params: {
      serviceId,
      date: formattedDate,
    },
  });
  return response.data;
}

export async function getAppointmentPayment(
  appointmentId: number,
): Promise<CreateAppointmentResponse> {
  const response = await api.get(`/api/appointment/${appointmentId}/payment`);
  return response.data;
}
