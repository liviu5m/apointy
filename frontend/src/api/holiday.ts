import type { BusinessHolidayData } from "@/lib/Types";
import api from "@/lib/client";

export async function createBusinessHoliday(
  data: BusinessHolidayData,
  serviceId: number,
) {
  const days = data.daysRecurring.map((el: boolean) => (el ? 1 : 0)).join("");

  const response = await api.post("/api/business-holiday", {
    ...data,
    daysRecurring: days,
    serviceId,
  });
  return response.data;
}

export async function updateBusinessHoliday(
  data: BusinessHolidayData,
  serviceId: number,
  id: number,
) {
  const days = data.daysRecurring.map((el: boolean) => (el ? 1 : 0)).join("");

  const response = await api.put(`/api/business-holiday/${id}`, {
    ...data,
    daysRecurring: days,
    serviceId,
  });
  return response.data;
}

export async function deleteBusinessHoliday(id: number) {
  const response = await api.delete(`/api/business-holiday/${id}`);
  return response.data;
}

export async function getBusinessHolidays(serviceId: number) {
  const response = await api.get("/api/business-holiday", {
    params: {
      serviceId,
    },
  });
  return response.data;
}
