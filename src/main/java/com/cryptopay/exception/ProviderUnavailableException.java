package com.cryptopay.exception;

/**
 * An external system (wallet node, client-data service) did not answer in time or failed.
 * The outcome of the call is unknown, so the caller must choose a safe state. Never shown to API callers
 * directly: the payment gets failure code PROVIDER_UNAVAILABLE instead.
 */
public class ProviderUnavailableException extends RuntimeException {

    public ProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ProviderUnavailableException(String message) {
        super(message);
    }
}
