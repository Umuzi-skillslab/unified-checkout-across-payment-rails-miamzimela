package com.paynestsystem.providers;

/**
 * Thrown when a transaction is sent to a provider that is down.
 */
public class ProviderUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ProviderUnavailableException(String providerName) {
        super(providerName + " is unavailable.");
    }
}