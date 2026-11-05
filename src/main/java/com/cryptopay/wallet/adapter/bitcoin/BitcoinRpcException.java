package com.cryptopay.wallet.adapter.bitcoin;

/** Bitcoin Core answered with an RPC error, e.g. -6 insufficient funds, -18 wallet not found. */
public class BitcoinRpcException extends RuntimeException {

    public static final int WALLET_NOT_FOUND = -18;
    public static final int INVALID_ADDRESS_OR_KEY = -5;
    public static final int INSUFFICIENT_FUNDS = -6;

    private final int code;

    public BitcoinRpcException(int code, String message) {
        super("Bitcoin RPC error " + code + ": " + message);
        this.code = code;
    }

    public int code() {
        return code;
    }
}
