package uz.kidstoon.common.error;

public enum ErrorRetryPolicy {
    RETRYABLE,             // Automatic backoff and retry
    REQUIRES_RECONNECT,    // OAuth grant expired or revoked, operator must re-authorize
    REQUIRES_EDIT,         // Validation error (metadata/prompt), human must adjust input
    FATAL                  // Critical unrecoverable failure
}
