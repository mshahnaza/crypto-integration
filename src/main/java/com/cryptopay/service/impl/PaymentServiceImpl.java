package com.cryptopay.service.impl;

import static com.cryptopay.db.enums.PaymentStatus.BALANCE_CHECKING;
import static com.cryptopay.db.enums.PaymentStatus.CLIENT_CHECKING;
import static com.cryptopay.db.enums.PaymentStatus.CLIENT_DATA_REQUESTED;
import static com.cryptopay.db.enums.PaymentStatus.WITHDRAWING;

import com.cryptopay.db.entity.Client;
import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.PaymentRepository;
import com.cryptopay.db.repository.PaymentStatusHistoryRepository;
import com.cryptopay.db.repository.specifications.PaymentSpecifications;
import com.cryptopay.dto.payment.filter.PaymentFilter;
import com.cryptopay.dto.payment.request.ChargeRequest;
import com.cryptopay.dto.payment.response.ChargeResult;
import com.cryptopay.dto.payment.response.PagePaymentResponse;
import com.cryptopay.dto.payment.response.PaymentResponse;
import com.cryptopay.exception.BadRequestException;
import com.cryptopay.exception.DuplicateResourceException;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.exception.ResourceNotFoundException;
import com.cryptopay.exception.TransferRejectedException;
import com.cryptopay.mapper.PaymentMapper;
import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.ClientData;
import com.cryptopay.provider.model.TransferCommand;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.ClientService;
import com.cryptopay.service.MerchantService;
import com.cryptopay.service.PaymentConfirmationService;
import com.cryptopay.service.PaymentService;
import com.cryptopay.service.PaymentStatusService;
import com.cryptopay.util.Hashing;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
 * This class only orchestrates: status rules live in PaymentStateMachine, external systems behind the
 * WalletProvider and ClientDataProvider interfaces.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 255;

    private final PaymentRepository paymentRepository;
    private final PaymentStatusHistoryRepository historyRepository;
    private final PaymentStatusService statusService;
    private final PaymentConfirmationService confirmationService;
    private final ClientService clientService;
    private final MerchantService merchantService;
    private final ClientDataProvider clientDataProvider;
    private final WalletProvider walletProvider;
    private final PaymentMapper mapper;

    // ========== CREATE (charge) ==========
    @Override
    public ChargeResult charge(AuthenticatedMerchant merchant, String idempotencyKey, ChargeRequest request) {
        Payment newPayment = newPayment(merchant, idempotencyKey, request);

        Optional<Payment> existing = findByIdempotencyKey(merchant.id(), idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), newPayment.getRequestHash());
        }
        Payment payment;
        try {
            payment = statusService.create(newPayment);
        } catch (DataIntegrityViolationException e) {
            // The same key arrived at the same moment and the other request saved first.
            Payment other = findByIdempotencyKey(merchant.id(), idempotencyKey).orElseThrow(() -> e);
            return replay(other, newPayment.getRequestHash());
        }

        ChargeProgress progress = new ChargeProgress(payment);
        checkClientAndFunds(progress).ifPresent(wallet -> withdraw(progress, wallet, merchant.walletRef()));
        log.info("Payment {} finished request with status {}", progress.payment.getId(), progress.payment.getStatus());
        return new ChargeResult(toResponse(progress.payment), false);
    }

    // ========== GET ==========
    @Override
    @Transactional(readOnly = true)
    public PaymentResponse get(Long id, Long merchantId) {
        return toResponse(findById(id, merchantId));
    }

    // ========== FIND BY ID ==========
    @Override
    public Payment findById(Long id, Long merchantId) {
        return paymentRepository
                .findByIdAndMerchant_IdAndDeletedFalse(id, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Payment " + id + " not found"));
    }

    // ========== FILTER ==========
    @Override
    @Transactional(readOnly = true)
    public PagePaymentResponse findAllWithFilter(Long merchantId, PaymentFilter filter) {
        PaymentFilter f = filter == null ? new PaymentFilter() : filter;
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        return mapper.toPageResponse(
                paymentRepository.findAll(PaymentSpecifications.filterBy(merchantId, f), f.toPageable(newestFirst)));
    }

    // ========== STEPS 1-3 ==========
    /** @return the client's wallet if the payment may go on to withdrawal */
    private Optional<String> checkClientAndFunds(ChargeProgress progress) {
        Payment p = progress.payment;
        try {
            progress.move(CLIENT_CHECKING, "checking client and wallet");
            Optional<Client> client = clientService.findClient(p.getMerchant().getId(), p.getClientId());
            if (client.isEmpty()) {
                return progress.fail(FailureCode.CLIENT_NOT_FOUND, "client " + p.getClientId() + " is not registered");
            }
            Optional<String> wallet =
                    Optional.ofNullable(client.get().getWalletRef()).filter(walletProvider::walletExists);
            if (wallet.isEmpty()) {
                return progress.fail(FailureCode.WALLET_NOT_FOUND, "client " + p.getClientId() + " has no wallet");
            }

            progress.move(CLIENT_DATA_REQUESTED, "client and wallet found, requesting client data");
            Optional<ClientData> data = clientDataProvider.getClientData(p.getClientId());
            if (data.isEmpty() || !data.get().isActive()) {
                return progress.fail(
                        FailureCode.CLIENT_REJECTED,
                        data.map(d -> "client status is " + d.status())
                                .orElse("client unknown to client-data service"));
            }

            progress.move(BALANCE_CHECKING, "client data received, checking balance");
            BigDecimal balance = walletProvider.getBalance(wallet.get(), p.getCurrency());
            if (balance.compareTo(p.getAmount()) < 0) {
                return progress.fail(
                        FailureCode.INSUFFICIENT_FUNDS,
                        "balance " + money(balance, p) + " is less than " + money(p.getAmount(), p));
            }
            // Saved BEFORE calling the wallet: if we crash during the transfer, the record already exists.
            progress.move(WITHDRAWING, "balance " + money(balance, p) + " is enough, sending transfer");
            return wallet;
        } catch (ProviderUnavailableException e) {
            log.warn(
                    "Payment {}: provider unavailable before transfer, nothing charged: {}", p.getId(), e.getMessage());
            return progress.fail(FailureCode.PROVIDER_UNAVAILABLE, e.getMessage());
        }
    }

    // ========== STEP 4-5 ==========
    private void withdraw(ChargeProgress progress, String clientWallet, String merchantWallet) {
        Payment p = progress.payment;
        String txId;
        try {
            txId = walletProvider.transfer(new TransferCommand(
                    clientWallet, merchantWallet, p.getAmount(), p.getCurrency(), String.valueOf(p.getId())));
        } catch (TransferRejectedException e) {
            // Balance covered the amount, but not amount + network fee: tell the merchant it is about money.
            progress.fail(
                    e.isNotEnoughFunds() ? FailureCode.INSUFFICIENT_FUNDS : FailureCode.TRANSFER_REJECTED,
                    e.getMessage());
            return;
        } catch (ProviderUnavailableException e) {
            // We do not know if the money moved. Never guess and never retry blindly (risk of double charge):
            // the payment stays WITHDRAWING and the background job asks the wallet later.
            log.warn("Payment {}: transfer result unknown, left in WITHDRAWING: {}", p.getId(), e.getMessage());
            return;
        }
        progress.payment = statusService.markTransferSent(p, txId);
        // With enough confirmations already (e.g. mock wallet) the answer is SUCCEEDED right away;
        // otherwise the payment stays CONFIRMING and the background job finishes it.
        progress.payment = confirmationService.checkConfirmations(progress.payment, clientWallet);
    }

    // ========== HELPERS ==========
    private Payment newPayment(AuthenticatedMerchant merchant, String idempotencyKey, ChargeRequest request) {
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException(
                    "IDEMPOTENCY_KEY_REQUIRED",
                    "Idempotency-Key must be 1.." + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        Currency currency = Currency.find(request.getCurrency())
                .filter(walletProvider::supports)
                .orElseThrow(() -> new BadRequestException("Unsupported currency: " + request.getCurrency()));
        BigDecimal amount = currency.normalize(request.getAmount());
        String requestHash = Hashing.sha256Hex(String.join(
                "|",
                request.getClientId(),
                amount.toPlainString(),
                currency.name(),
                Objects.toString(request.getReference(), ""),
                Objects.toString(request.getCallbackUrl(), "")));
        return Payment.builder()
                .merchant(merchantService.getReference(merchant.id()))
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .clientId(request.getClientId())
                .amount(amount)
                .currency(currency)
                .reference(request.getReference())
                .callbackUrl(request.getCallbackUrl())
                .build();
    }

    private Optional<Payment> findByIdempotencyKey(Long merchantId, String idempotencyKey) {
        return paymentRepository.findByMerchant_IdAndIdempotencyKeyAndDeletedFalse(merchantId, idempotencyKey);
    }

    /** Same key again: same body = return the stored payment, different body = error. Never charges twice. */
    private ChargeResult replay(Payment existing, String requestHash) {
        if (!Hashing.sameHash(existing.getRequestHash(), requestHash)) {
            throw new DuplicateResourceException(
                    "DUPLICATE_REQUEST",
                    "Idempotency-Key " + existing.getIdempotencyKey() + " was already used for a different request");
        }
        log.info("Repeated request, returning payment {} without charging again", existing.getId());
        return new ChargeResult(toResponse(existing), true);
    }

    private PaymentResponse toResponse(Payment payment) {
        return mapper.toResponse(
                payment, historyRepository.findByPayment_IdAndDeletedFalseOrderByIdAsc(payment.getId()));
    }

    private static String money(BigDecimal amount, Payment payment) {
        return payment.getCurrency().normalize(amount).toPlainString() + " " + payment.getCurrency();
    }

    /** The payment of one charge request; each step replaces it with the freshly saved version. */
    private final class ChargeProgress {
        private Payment payment;

        private ChargeProgress(Payment payment) {
            this.payment = payment;
        }

        private void move(PaymentStatus status, String reason) {
            payment = statusService.move(payment, status, reason);
        }

        private Optional<String> fail(FailureCode code, String detail) {
            payment = statusService.fail(payment, code, detail);
            return Optional.empty();
        }
    }
}
