package furrynix.grenadehelper.auth;

/** Progress of the in-mod access request while the device is {@link AccessState#DENIED}. */
public enum AccessRequestState {
    /** Nothing sent yet. */
    IDLE,
    SUBMITTING,
    /** The request did not reach the server or the server failed; sending again is safe. */
    NETWORK_ERROR,
    RATE_LIMITED,
    /** This server or device cannot take requests; the IDs have to be sent by hand. */
    UNAVAILABLE
}
