package furrynix.grenadehelper.auth;

public enum AccessState {
    UNCONFIGURED,
    CHECKING,
    GRANTED,
    GRACE,
    /** Not on the allowlist; an access request can be sent from the access screen. */
    DENIED,
    /** An access request is stored on the server and waits for the operator. */
    PENDING,
    /** The operator switched this device off or its access expired; a new request is not accepted. */
    REVOKED,
    UPDATE_REQUIRED,
    ERROR
}
