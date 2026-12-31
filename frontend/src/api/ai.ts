import api from "@/lib/client";

export type AiServiceItem = {
  serviceId: number;
  name: string;
  category: string | null;
  durationMinutes: number | null;
  price: number | null;
  currency: string | null;
  date: string | null;
  time: string | null;
};

export type AiSlotItem = {
  serviceId: number;
  name: string;
  date: string;
  time: string;
  endTime: string | null;
  durationMinutes: number | null;
};

export type AiHolidayItem = {
  serviceId: number | null;
  name: string | null;
  reason: string | null;
  type: string | null;
  date: string | null;
  startTime: string | null;
  endTime: string | null;
  daysRecurring: boolean[] | null;
};

export type AiType =
  | "service"
  | "services"
  | "appointments"
  | "holidays"
  | "notfound"
  | "unknown";

export type AiAnswer = {
  type: AiType;
  data: (AiServiceItem | AiSlotItem | AiHolidayItem)[];
  note: string;
};

export async function getAiMessage(message: string): Promise<AiAnswer> {
  const response = await api.post("/api/ai/message", { message });
  // The backend guard fallback has no type/data. Normalize it.
  const raw = response.data ?? {};
  return {
    type: (raw.type as AiType) ?? "notfound",
    data: Array.isArray(raw.data) ? raw.data : [],
    note: typeof raw.note === "string" ? raw.note : "",
  };
}
