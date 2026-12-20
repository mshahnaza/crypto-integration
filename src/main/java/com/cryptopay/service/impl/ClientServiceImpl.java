package com.cryptopay.service.impl;

import com.cryptopay.db.entity.Client;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.repository.ClientRepository;
import com.cryptopay.dto.client.response.BalanceResponse;
import com.cryptopay.exception.BadRequestException;
import com.cryptopay.exception.ResourceNotFoundException;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.service.ClientService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final WalletProvider walletProvider;

    @Override
    @Transactional(readOnly = true)
    public Optional<Client> findClient(Long merchantId, String clientId) {
        return clientRepository.findByMerchant_IdAndExternalIdAndDeletedFalse(merchantId, clientId);
    }

    // No transaction here: a slow wallet node must not hold a database connection.
    @Override
    public BalanceResponse getBalance(Long merchantId, String clientId, String currencyCode) {
        Currency currency = Currency.find(currencyCode)
                .filter(walletProvider::supports)
                .orElseThrow(() -> new BadRequestException("Unsupported currency: " + currencyCode));
        Client client = findClient(merchantId, clientId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("CLIENT_NOT_FOUND", "Client " + clientId + " is not registered"));
        String wallet = Optional.ofNullable(client.getWalletRef())
                .filter(walletProvider::walletExists)
                .orElseThrow(() ->
                        new ResourceNotFoundException("WALLET_NOT_FOUND", "Client " + clientId + " has no wallet"));
        String balance =
                currency.normalize(walletProvider.getBalance(wallet, currency)).toPlainString();
        return new BalanceResponse(clientId, balance, currency);
    }
}
