package com.cryptopay.payment.application;

import static com.cryptopay.payment.domain.PaymentStatus.BALANCE_CHECKING;
import static com.cryptopay.payment.domain.PaymentStatus.CLIENT_CHECKING;
import static com.cryptopay.payment.domain.PaymentStatus.CLIENT_DATA_REQUESTED;
import static com.cryptopay.payment.domain.PaymentStatus.WITHDRAWING;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.domain.RegisteredClient;
import com.cryptopay.client.port.ClientDataProvider;
import com.cryptopay.client.port.ClientRegistry;
import com.cryptopay.payment.domain.ChargeRequest;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.PaymentRepository;
import com.cryptopay.shared.Hashing;
import com.cryptopay.shared.domain.Currency;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.DomainValidationException;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The charge scenario, step by step:
 * <ol>
 *   <li>does the client exist and have a wallet?</li>
 *   <li>request client data from the external client-data service ("ABC")</li>
 *   <li>is there enough money in the wallet?</li>
 *   <li>withdraw: transfer from the client wallet to the merchant wallet</li>
 *   <li>record the result and answer</li>
 * </ol>
 * Every step is saved before the next external call, so after a crash we always know where we stopped.
 * This class only orchestrates: rules live in {@link Payment}, I/O behind ports (wallet, client data, DB).
 */
@Service
public class ChargeClientService implements ChargeClientUseCase {

    private static final Logger log = LoggerFactory.getLogger(ChargeClientService.class);

    private final PaymentRepository payments;
    private final ClientRegistry clients;
    private final ClientDataProvider clientData;
    private final WalletGateway wallet;
    private final PaymentConfirmationService confirmations;
    private final CurrencyRegistry currencies;
    private final Clock clock;

    public ChargeClientService(
            PaymentRepository payments,
            ClientRegistry clients,
            ClientDataProvider clientData,
            WalletGateway wallet,
            PaymentConfirmationService confirmations,
            CurrencyRegistry currencies,
            Clock clock) {
        this.payments = payments;
        this.clients = clients;
        this.clientData = clientData;
        this.wallet = wallet;
        this.confirmations = confirmations;
        this.currencies = currencies;
        this.clock = clock;
    }

    @Override
    public ChargeResult charge(ChargeCommand command) {
        ChargeRequest request = toChargeRequest(command);
        Payment payment = Payment.create(PaymentId.newId(), request, clock.instant());

        Optional<Payment> existing = payments.insertIfAbsent(payment);
        if (existing.isPresent()) {
            if (!existing.get().request().requestHash().equals(request.requestHash())) {
                throw new DuplicateRequestException(request.idempotencyKey());
            }
            log.info(
                    "Repeated request, returning payment {} without charging again",
                    existing.get().id());
            return new ChargeResult(existing.get(), true);
        }

        log.info("Payment {} created: {} from client {}", payment.id(), request.amount(), request.clientId());
        checkClientAndFunds(payment)
                .ifPresent(clientWallet ->
                        withdraw(payment, clientWallet, command.merchant().walletRef()));
        log.info("Payment {} finished request with status {}", payment.id(), payment.status());
        return new ChargeResult(payment, false);
    }

    /** Steps 1-3. @return the client's wallet if the payment may go on to withdrawal */
    private Optional<String> checkClientAndFunds(Payment payment) {
        ChargeRequest request = payment.request();
        try {
            move(payment, CLIENT_CHECKING, "checking client and wallet");
            Optional<RegisteredClient> client = clients.find(request.merchantId(), request.clientId());
            if (client.isEmpty()) {
                return fail(
                        payment, FailureCode.CLIENT_NOT_FOUND, "client " + request.clientId() + " is not registered");
            }
            Optional<String> clientWallet = client.get().wallet().filter(wallet::walletExists);
            if (clientWallet.isEmpty()) {
                return fail(payment, FailureCode.WALLET_NOT_FOUND, "client " + request.clientId() + " has no wallet");
            }

            move(payment, CLIENT_DATA_REQUESTED, "client and wallet found, requesting client data");
            Optional<ClientData> data = clientData.getClientData(request.clientId());
            if (data.isEmpty() || !data.get().isActive()) {
                return fail(
                        payment,
                        FailureCode.CLIENT_REJECTED,
                        data.map(d -> "client status is " + d.status())
                                .orElse("client unknown to client-data service"));
            }

            move(payment, BALANCE_CHECKING, "client data received, checking balance");
            Money balance =
                    wallet.getBalance(clientWallet.get(), request.amount().currency());
            if (balance.isLessThan(request.amount())) {
                return fail(
                        payment,
                        FailureCode.INSUFFICIENT_FUNDS,
                        "balance " + balance + " is less than " + request.amount());
            }

            // Saved BEFORE calling the wallet: if we crash during the transfer, the record already exists.
            move(payment, WITHDRAWING, "balance " + balance + " is enough, sending transfer");
            return clientWallet;
        } catch (ProviderUnavailableException e) {
            log.warn(
                    "Payment {}: provider unavailable before transfer, nothing was charged: {}",
                    payment.id(),
                    e.getMessage());
            return fail(payment, FailureCode.PROVIDER_UNAVAILABLE, e.getMessage());
        }
    }

    /** Step 4. */
    private void withdraw(Payment payment, String clientWallet, String merchantWallet) {
        TransferRequest transfer = new TransferRequest(
                clientWallet,
                merchantWallet,
                payment.request().amount(),
                payment.id().toString());
        String txId;
        try {
            txId = wallet.transfer(transfer);
        } catch (TransferRejectedException e) {
            fail(payment, FailureCode.TRANSFER_REJECTED, e.getMessage());
            return;
        } catch (ProviderUnavailableException e) {
            // We do not know if the money moved. Never guess and never retry blindly (risk of double charge):
            // the payment stays WITHDRAWING and PaymentConfirmationService asks the wallet later.
            log.warn(
                    "Payment {}: transfer result unknown, left in WITHDRAWING for recovery: {}",
                    payment.id(),
                    e.getMessage());
            return;
        }
        payment.markTransferSent(txId, clock.instant());
        payments.update(payment);

        // Step 5: with enough confirmations already (e.g. mock wallet) the answer is SUCCEEDED right away;
        // otherwise the payment stays CONFIRMING and the background job finishes it.
        confirmations.checkConfirmations(payment, clientWallet);
    }

    private ChargeRequest toChargeRequest(ChargeCommand command) {
        Currency currency = currencies
                .find(command.currency())
                .filter(wallet::supports)
                .orElseThrow(() -> new DomainValidationException("Unsupported currency: " + command.currency()));
        Money amount = new Money(command.amount(), currency);
        ClientId clientId = new ClientId(command.clientId());
        String requestHash = Hashing.sha256Hex(String.join(
                "|",
                clientId.value(),
                amount.amount().toPlainString(),
                currency.code(),
                Objects.toString(command.reference(), ""),
                Objects.toString(command.callbackUrl(), "")));
        return new ChargeRequest(
                command.merchant().id(),
                command.idempotencyKey(),
                requestHash,
                clientId,
                amount,
                command.reference(),
                command.callbackUrl());
    }

    private void move(Payment payment, PaymentStatus status, String reason) {
        payment.moveTo(status, reason, clock.instant());
        payments.update(payment);
    }

    private Optional<String> fail(Payment payment, FailureCode code, String detail) {
        payment.fail(code, detail, clock.instant());
        payments.update(payment);
        log.info("Payment {} ended with {}", payment.id(), code);
        return Optional.empty();
    }
}
