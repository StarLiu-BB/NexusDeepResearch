import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { AuthResponse, UserProfileResponse } from "../lib/types";

interface AppStoreState {
  accessToken: string | null;
  expiresAt: string | null;
  user: UserProfileResponse | null;
  activeTaskId: string | null;
  setSession: (session: AuthResponse) => void;
  clearSession: () => void;
  setActiveTaskId: (taskId: string | null) => void;
  isAuthenticated: () => boolean;
}

export const useAppStore = create<AppStoreState>()(
  persist(
    (set, get) => ({
      accessToken: null,
      expiresAt: null,
      user: null,
      activeTaskId: null,
      setSession: (session) => {
        set({
          accessToken: session.accessToken,
          expiresAt: session.expiresAt,
          user: session.user
        });
      },
      clearSession: () => {
        set({
          accessToken: null,
          expiresAt: null,
          user: null,
          activeTaskId: null
        });
      },
      setActiveTaskId: (taskId) => {
        set({ activeTaskId: taskId });
      },
      isAuthenticated: () => {
        return Boolean(get().accessToken && get().user);
      }
    }),
    {
      name: "nexus-deepresearch-auth"
    }
  )
);
