package com.cryptopay.controller;

import com.cryptopay.dto.client.response.BalanceResponse;
import com.cryptopay.dto.common.BaseResponse;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.ClientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.base-path}/clients")
@RequiredArgsConstructor
@Tag(name = "OPERATIONS: Clients", description = "Read the wallets of the merchant's clients")
public class ClientController extends BaseController {

    private final ClientService service;

    @GetMapping("/{clientId}/balance")
    @Operation(
            summary = "Wallet balance of a client",
            description = "404 = the client is unknown or has no wallet, 503 = the wallet node does not answer")
    public ResponseEntity<BaseResponse<BalanceResponse>> balance(
            @Parameter(hidden = true) @RequestAttribute(AuthenticatedMerchant.ATTRIBUTE) AuthenticatedMerchant merchant,
            @Parameter(description = "Client id", example = "alice") @PathVariable String clientId,
            @Parameter(description = "Currency code") @RequestParam(defaultValue = "BTC") String currency) {
        return ok(service.getBalance(merchant.id(), clientId, currency));
    }
}
