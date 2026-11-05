package com.cryptopay.wallet.adapter.bitcoin;

import com.cryptopay.shared.domain.Currency;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.cryptopay.wallet.adapter.resilience.WalletGatewayConfig;
import com.cryptopay.wallet.port.TransactionStatus;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Real wallet: Bitcoin Core (open source) over JSON-RPC, running in regtest mode (a private local
 * blockchain, so the demo is free and fast). The same code works with testnet by changing the node config.
 *
 * <p>Custodial model: every client has their own wallet inside the node ({@code walletRef} = wallet name),
 * the merchant has one too. A charge = {@code sendtoaddress} from the client wallet to a fresh address
 * of the merchant wallet, with our payment id stored as the transaction comment.
 */
@Component
@Qualifier(WalletGatewayConfig.WALLET_ADAPTER)
@ConditionalOnProperty(name = "wallet.provider", havingValue = "bitcoin-regtest")
public class BitcoinRegtestWalletGateway implements WalletGateway {

    private static final int LIST_TRANSACTIONS_LIMIT = 500;

    private final BitcoinRpcClient rpc;

    @Autowired
    public BitcoinRegtestWalletGateway(BitcoinProperties properties, RestClient.Builder builder) {
        this(new BitcoinRpcClient(properties, builder));
    }

    BitcoinRegtestWalletGateway(BitcoinRpcClient rpc) {
        this.rpc = rpc;
    }

    @Override
    public boolean supports(Currency currency) {
        return CurrencyRegistry.BTC.equals(currency);
    }

    @Override
    public boolean walletExists(String walletRef) {
        for (JsonNode loaded : rpc.call("listwallets", List.of())) {
            if (loaded.asText().equals(walletRef)) {
                return true;
            }
        }
        try {
            rpc.call("loadwallet", List.of(walletRef)); // wallet exists on disk but is not loaded yet
            return true;
        } catch (BitcoinRpcException e) {
            return false;
        }
    }

    @Override
    public Money getBalance(String walletRef, Currency currency) {
        try {
            return new Money(rpc.callWallet(walletRef, "getbalance", List.of()).decimalValue(), CurrencyRegistry.BTC);
        } catch (BitcoinRpcException e) {
            throw new ProviderUnavailableException("wallet node could not read the balance", e);
        }
    }

    @Override
    public String transfer(TransferRequest request) {
        // Any RPC error means the node refused, so nothing was sent. Timeouts are NOT caught here:
        // they surface as ProviderUnavailableException because the result is unknown.
        try {
            String address = rpc.callWallet(request.toWallet(), "getnewaddress", List.of())
                    .asText();
            return rpc.callWallet(
                            request.fromWallet(),
                            "sendtoaddress",
                            Map.of(
                                    "address", address,
                                    "amount", request.amount().amount(),
                                    "comment", request.reference()))
                    .asText();
        } catch (BitcoinRpcException e) {
            throw new TransferRejectedException(
                    e.code() == BitcoinRpcException.INSUFFICIENT_FUNDS
                            ? "not enough funds for the amount plus the network fee"
                            : "wallet node refused the transfer");
        }
    }

    @Override
    public TransactionStatus getTransactionStatus(String walletRef, String txId) {
        try {
            int confirmations = rpc.callWallet(walletRef, "gettransaction", List.of(txId))
                    .path("confirmations")
                    .asInt();
            // Negative confirmations = the transaction conflicts with the chain and will never confirm.
            return confirmations < 0
                    ? TransactionStatus.droppedTransaction()
                    : TransactionStatus.confirmations(confirmations);
        } catch (BitcoinRpcException e) {
            if (e.code() == BitcoinRpcException.INVALID_ADDRESS_OR_KEY) {
                return TransactionStatus.droppedTransaction(); // unknown transaction
            }
            throw new ProviderUnavailableException("wallet node could not read the transaction", e);
        }
    }

    @Override
    public Optional<String> findTransferByReference(String walletRef, String reference) {
        JsonNode transactions;
        try {
            transactions = rpc.callWallet(walletRef, "listtransactions", List.of("*", LIST_TRANSACTIONS_LIMIT, 0));
        } catch (BitcoinRpcException e) {
            throw new ProviderUnavailableException("wallet node could not list transactions", e);
        }
        for (JsonNode tx : transactions) {
            if ("send".equals(tx.path("category").asText())
                    && reference.equals(tx.path("comment").asText())) {
                return Optional.of(tx.path("txid").asText());
            }
        }
        return Optional.empty();
    }
}
