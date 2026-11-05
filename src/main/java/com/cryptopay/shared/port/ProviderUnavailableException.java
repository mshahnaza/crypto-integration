package com.cryptopay.shared.port;

/**
 * An external system (wallet node, client-data service) did not answer in time or failed.
 * The outcome of the call is unknown, so callers must choose a safe state.
 */
public class ProviderUnavailableException extends RuntimeException {

    public ProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ProviderUnavailableException(String message) {
        super(message);
    }
}
