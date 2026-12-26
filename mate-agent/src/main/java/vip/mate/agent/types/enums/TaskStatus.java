package vip.mate.agent.types.enums;

public enum TaskStatus {
    PLANNING,
    WAITING_APPROVAL,
    RUNNING,
    VERIFYING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    ROLLED_BACK;

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == CANCELLED || this == ROLLED_BACK;
    }
}
