import type { LoginData, PasswordResetData, SignupData } from "@/lib/Types";
import api from "@/lib/client";
import { setAccessToken } from "@/lib/authToken";

export async function signupUser(data: SignupData) {
  const response = await api.post("/auth/signup", data);
  return response.data;
}

export async function checkVerificationCode(
  verificationCode: string,
  userId: number,
) {
  const response = await api.post("/auth/verify", {
    verificationCode,
    userId,
  });
  return response.data;
}

export async function resendVerificationCode(userId: number) {
  const response = await api.post("/auth/resend", {
    userId,
  });
  return response.data;
}

export async function authenticateUser(data: LoginData) {
  const response = await api.post("/auth/login", data);
  return response.data;
}

export async function getUser() {
  const response = await api.get("/auth/jwt");
  return response.data;
}

export async function logoutUser() {
  const response = await api.post("/auth/logout", {});
  setAccessToken(null);
  return response.data;
}

export async function sendResetUserPasswordEmail(email: string) {
  const response = await api.post("/auth/password-email", {
    email,
  });
  return response.data;
}

export async function checkPasswordVerificationCodeFunc(
  email: string,
  code: string,
) {
  const response = await api.put("/auth/password-code", {
    email,
    code,
  });
  return response.data;
}

export async function resendPasswordVerificationCodeFunc(email: string) {
  const response = await api.put("/auth/password-code-resend", {
    email,
  });
  return response.data;
}

export async function resetPasswordFunc(
  data: PasswordResetData,
  email: string,
) {
  const response = await api.put("/auth/password-reset", {
    ...data,
    email,
  });
  return response.data;
}

export async function googleSyncAccount(role: string, token: string) {
  const response = await api.post("/auth/google-sync", {
    role,
    token,
  });
  return response.data;
}
