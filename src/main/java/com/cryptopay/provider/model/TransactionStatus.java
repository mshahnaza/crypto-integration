package com.cryptopay.provider.model;

/**
 * @param confirmations number of blocks on top of the transaction (0 = in mempool)
 * @param dropped       the network rejected or replaced the transaction; it will never confirm
 */
public record TransactionStatus(int confirmations, boolean dropped) {

    public static TransactionStatus confirmations(int confirmations) {
        return new TransactionStatus(confirmations, false);
    }

    public static TransactionStatus droppedTransaction() {
        return new TransactionStatus(0, true);
    }
}
