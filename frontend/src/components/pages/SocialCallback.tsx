import { googleSyncAccount } from "@/api/user";
import { useMutation } from "@tanstack/react-query";
import type { AxiosError } from "axios";
import { Store, User } from "lucide-react";
import { useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { toast } from "react-toastify";
import { useAppContext } from "@/lib/AppProvider";
import { setAccessToken } from "@/lib/authToken";

const SocialCallback = () => {
  const navigate = useNavigate();
  const [role, setRole] = useState("");
  const [searchParams] = useSearchParams();
  const { setUser } = useAppContext();

  const { mutate: login, isPending } = useMutation({
    mutationKey: ["oauth2-user"],
    mutationFn: () =>
      googleSyncAccount(role, searchParams.get("access_token") || ""),
    onSuccess: (data) => {
      setAccessToken(data.accessToken);
      console.log(data);
      setUser(data.user);
      navigate("/");
    },
    onError: (err: AxiosError) => {
      if (
        err?.response?.data ==
        "You can log in only using credentials to this account"
      ) {
        navigate("/auth/login", {
          state: {
            error: "You can only log in to that account using credentials",
          },
        });
        return;
      }
      toast.error(
        typeof err.response?.data === "string"
          ? err.response.data
          : "Google login failed. Please try again.",
      );
    },
  });

  return (
    <div className="flex items-center justify-center h-screen w-screen flex-col">
      <div>
        <h2 className="text-center text-4xl font-bold">
          The Final Step of your login
        </h2>
        <h4 className="text-gray-600 text-xl text-center font-semibold my-5">
          I am ...
        </h4>
      </div>
      <div className="grid grid-cols-2 gap-4 mt-2">
        <button
          type="button"
          onClick={() => setRole("customer")}
          className={`flex flex-col items-center justify-center p-10 rounded-lg border-2 transition-all cursor-pointer ${
            role === "customer"
              ? "border-cyan-600 bg-cyan-50 text-cyan-700"
              : "border-slate-200 hover:border-slate-300 text-slate-600"
          }`}
        >
          <User className="h-10 w-10 mb-2" />
          <span className="text-sm font-medium">Customer</span>
        </button>
        <button
          type="button"
          onClick={() => setRole("business_owner")}
          className={`flex flex-col items-center justify-center p-10 rounded-lg border-2 transition-all cursor-pointer ${
            role === "business_owner"
              ? "border-cyan-600 bg-cyan-50 text-cyan-700"
              : "border-slate-200 hover:border-slate-300 text-slate-600"
          }`}
        >
          <Store className="h-10 w-10 mb-2" />
          <span className="text-sm font-medium">Business</span>
        </button>
      </div>
      <button
        className={`w-[400px] py-3 rounded-lg text-center font-semibold mt-10 cursor-pointer ${
          role && !isPending
            ? "bg-[#0891B2] text-white hover:scale-105"
            : "bg-gray-200 text-gray-600"
        }`}
        onClick={() => {
          if (role && !isPending) login();
        }}
      >
        {isPending ? "Please wait..." : "Submit"}
      </button>
    </div>
  );
};

export default SocialCallback;
