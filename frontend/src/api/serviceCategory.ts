import api from "@/lib/client";

export async function getAllServiceCategories() {
  const response = await api.get("/api/service-category");
  return response.data;
}
