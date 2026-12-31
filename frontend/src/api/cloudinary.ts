import api from "@/lib/client";

export async function uploadImage(image: File | undefined) {
  const response = await api.post(
    "/api/cloudinary",
    {
      file: image,
    },
    {
      headers: {
        "Content-Type": "multipart/form-data",
      },
    },
  );
  return response.data;
}
