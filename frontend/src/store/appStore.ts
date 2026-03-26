import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { StoredKnowledgeBase } from "../lib/types";

interface AppStoreState {
  userId: string;
  activeTaskId: string | null;
  knowledgeBasesByUser: Record<string, StoredKnowledgeBase[]>;
  ensureUserId: () => void;
  setUserId: (userId: string) => void;
  setActiveTaskId: (taskId: string | null) => void;
  addKnowledgeBase: (entry: StoredKnowledgeBase) => void;
  getKnowledgeBasesForUser: (userId: string) => StoredKnowledgeBase[];
}

function createUserId() {
  return `nexus-${crypto.randomUUID()}`;
}

export const useAppStore = create<AppStoreState>()(
  persist(
    (set, get) => ({
      userId: "",
      activeTaskId: null,
      knowledgeBasesByUser: {},
      ensureUserId: () => {
        if (get().userId) {
          return;
        }
        set({ userId: createUserId() });
      },
      setUserId: (userId) => {
        const trimmed = userId.trim();
        set({
          userId: trimmed || createUserId()
        });
      },
      setActiveTaskId: (taskId) => {
        set({ activeTaskId: taskId });
      },
      addKnowledgeBase: (entry) => {
        const current = get().knowledgeBasesByUser[entry.userId] || [];
        const nextEntries = [entry, ...current.filter((item) => item.kbId !== entry.kbId)];

        set({
          knowledgeBasesByUser: {
            ...get().knowledgeBasesByUser,
            [entry.userId]: nextEntries
          }
        });
      },
      getKnowledgeBasesForUser: (userId) => {
        return get().knowledgeBasesByUser[userId] || [];
      }
    }),
    {
      name: "nexus-deepresearch-frontend"
    }
  )
);
