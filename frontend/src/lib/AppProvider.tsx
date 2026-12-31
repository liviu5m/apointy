"use client";

import React, { createContext, useContext, useEffect, useState } from "react";
import type { ReactNode } from "react";
import { useQuery } from "@tanstack/react-query";
import type { User } from "./Types";
import { ToastContainer } from "react-toastify";
import { getUser } from "@/api/user";
import Loader from "@/components/elements/common/Loader";
import { refreshAccessToken } from "@/lib/client";

interface AppContextType {
  user: User | null;
  setUser: React.Dispatch<React.SetStateAction<User | null>>;
}

const AppContext = createContext<AppContextType | undefined>(undefined);

interface AppProviderProps {
  children: ReactNode;
}

export const AppProvider: React.FC<AppProviderProps> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);

  const { data, isPending, isError } = useQuery({
    queryKey: ["jwt-user"],
    retry: false,
    queryFn: async () => {
      const token = await refreshAccessToken();
      if (!token) return null;
      return getUser();
    },
  });
  useEffect(() => {
    if (data && typeof data === "object") setUser(data);
    if (isError || data === null) setUser(null);
  }, [data, isError]);

  return isPending ? (
    <Loader />
  ) : (
    <AppContext.Provider
      value={{
        user,
        setUser,
      }}
    >
      {children}
      <ToastContainer />
    </AppContext.Provider>
  );
};

export const useAppContext = (): AppContextType => {
  const context = useContext(AppContext);
  if (!context) {
    throw new Error("useAppContext must be used within an AppProvider");
  }
  return context;
};
