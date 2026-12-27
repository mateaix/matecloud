package vip.mate.agent.domain.model.valobj;

public enum LlmFailureKind {
    AUTH,
    INSUFFICIENT_BALANCE,
    RATE_LIMIT,
    MODEL_NOT_FOUND,
    TIMEOUT,
    UNAVAILABLE,
    BAD_REQUEST,
    UNKNOWN
}
