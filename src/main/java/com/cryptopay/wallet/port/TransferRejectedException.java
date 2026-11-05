package com.cryptopay.wallet.port;

/** The wallet answered and refused the transfer (e.g. not enough money for amount + fee). Nothing was sent. */
public class TransferRejectedException extends RuntimeException {

    public TransferRejectedException(String message) {
        super(message);
    }
}
