import type { ServiceData } from "@/lib/Types";
import api from "@/lib/client";

type FilterData = {
  name: string;
  duration: string;
  categoryId: string;
  prices: number[];
};

export async function createServiceFunc(data: ServiceData) {
  const response = await api.post("/api/service", data);
  return response.data;
}

export async function getAllServicesByUserId() {
  const response = await api.get("/api/service/user-id");
  return response.data;
}

export async function getAllServices(
  data: FilterData,
  page: number,
  pageSize: number,
) {
  const response = await api.get("/api/service", {
    params: {
      name: data.name || null,
      duration:
        data.duration !== "all" && data.duration !== "" ? data.duration : null,
      categoryId:
        data.categoryId !== "all" && data.categoryId !== ""
          ? data.categoryId
          : null,
      minPrice: data.prices[0],
      maxPrice: data.prices[1],
      page: page - 1,
      size: pageSize,
    },
  });
  return response.data;
}

export async function updateService(data: ServiceData, serviceId: number) {
  const response = await api.put(`/api/service/${serviceId}`, data);
  return response.data;
}

export async function deleteService(serviceId: number) {
  const response = await api.delete(`/api/service/${serviceId}`);
  return response.data;
}

export async function getPriceRange() {
  const response = await api.get("/api/service/price");
  return response.data;
}

export async function getQueuePosition(id: number) {
  const response = await api.get(`/api/appointment/${id}/queue-position`);
  return response.data;
}
