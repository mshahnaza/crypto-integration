package com.cryptopay.payment.adapter.in.web;

import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentStatusChange;
import java.time.Instant;
import java.util.List;

public record PaymentResponse(
        String paymentId,
        String status,
        String message,
        String failureCode,
        String clientId,
        String amount,
        String currency,
        String reference,
        String txId,
        Instant createdAt,
        Instant updatedAt,
        List<StatusChange> history) {

    public record StatusChange(String from, String to, String reason, Instant at) {

        static StatusChange of(PaymentStatusChange change) {
            return new StatusChange(
                    change.from() == null ? null : change.from().name(),
                    change.to().name(),
                    change.reason(),
                    change.at());
        }
    }

    public static PaymentResponse of(Payment payment) {
        return new PaymentResponse(
                payment.id().toString(),
                payment.status().name(),
                message(payment),
                payment.failureCode().map(Enum::name).orElse(null),
                payment.request().clientId().value(),
                payment.request().amount().amount().toPlainString(),
                payment.request().amount().currency().code(),
                payment.request().reference(),
                payment.txId().orElse(null),
                payment.createdAt(),
                payment.updatedAt(),
                payment.history().stream().map(StatusChange::of).toList());
    }

    private static String message(Payment payment) {
        return switch (payment.status()) {
            case SUCCEEDED -> "Charged successfully";
            case CONFIRMING -> "Money sent, waiting for blockchain confirmation";
            case WITHDRAWING -> "Transfer result is being checked, the payment will be finished automatically";
            case CLIENT_NOT_FOUND -> "Client not found";
            case WALLET_NOT_FOUND -> "Client has no crypto wallet";
            case INSUFFICIENT_FUNDS -> "Not enough funds in the client's wallet";
            case FAILED ->
                payment.failureCode().map(PaymentResponse::failureMessage).orElse("Payment failed");
            default -> "Processing";
        };
    }

    private static String failureMessage(FailureCode code) {
        return switch (code) {
            case CLIENT_REJECTED -> "Client was rejected by the client-data service";
            case PROVIDER_UNAVAILABLE -> "External service unavailable, nothing was charged";
            case TRANSFER_REJECTED -> "Wallet rejected the transfer, nothing was charged";
            case TRANSACTION_DROPPED -> "Transaction was dropped by the network";
            default -> "Payment failed";
        };
    }
}
