package com.nexus.entity;

public enum TaskPhase {
    PENDING,
    RUNNING,
    RETRIEVING,
    ANALYZING,
    GENERATING_REPORT,
    COMPLETED,
    FAILED,
    CANCELED,
    TIMEOUT,
    RETRYING
}
