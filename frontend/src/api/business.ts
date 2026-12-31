import type { Business } from "@/lib/Types";
import api from "@/lib/client";

export async function getBusiness() {
  const response = await api.get("/api/business");
  return response.data;
}

export async function updateBusinessFunc(data: Business, imageUrl: string) {
  console.log(data, imageUrl);

  const response = await api.put(`/api/business/${data.id}`, {
    ...data,
    imageUrl: imageUrl ? imageUrl : data.imageUrl,
  });
  return response.data;
}
