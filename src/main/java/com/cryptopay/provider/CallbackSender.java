package com.cryptopay.provider;

import com.cryptopay.provider.model.CallbackMessage;

/**
 * Notifies a merchant that a payment is finished. Today: HTTP POST to the merchant's callbackUrl
 * ({@code HttpCallbackSender}); a message queue would be one more implementation.
 */
public interface CallbackSender {

    /** @throws com.cryptopay.exception.CallbackDeliveryException if the merchant did not accept it */
    void send(CallbackMessage message);
}
