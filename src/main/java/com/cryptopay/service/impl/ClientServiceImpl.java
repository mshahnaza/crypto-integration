package com.cryptopay.service.impl;

import com.cryptopay.db.entity.Client;
import com.cryptopay.db.repository.ClientRepository;
import com.cryptopay.service.ClientService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<Client> findClient(Long merchantId, String clientId) {
        return clientRepository.findByMerchant_IdAndExternalIdAndDeletedFalse(merchantId, clientId);
    }
}
