package com.nexus.agent;

public final class ResearchTaskContextHolder {

    private static final ThreadLocal<String> TASK_ID_HOLDER = new ThreadLocal<>();
    private static final ThreadLocal<String> KB_ID_HOLDER = new ThreadLocal<>();

    private ResearchTaskContextHolder() {
    }

    public static void setTaskId(String taskId) {
        TASK_ID_HOLDER.set(taskId);
    }

    public static void setContext(String taskId, String kbId) {
        TASK_ID_HOLDER.set(taskId);
        if (kbId == null || kbId.isBlank()) {
            KB_ID_HOLDER.remove();
            return;
        }
        KB_ID_HOLDER.set(kbId.trim());
    }

    public static String getTaskId() {
        return TASK_ID_HOLDER.get();
    }

    public static String getKbId() {
        return KB_ID_HOLDER.get();
    }

    public static void clear() {
        TASK_ID_HOLDER.remove();
        KB_ID_HOLDER.remove();
    }
}
