package com.cryptopay.security;

/** The merchant that made the current request (found by its X-API-Key). */
public record AuthenticatedMerchant(Long id, String name, String walletRef) {

    /** Name of the request attribute that holds it. */
    public static final String ATTRIBUTE = "authenticatedMerchant";
}
