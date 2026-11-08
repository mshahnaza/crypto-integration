package com.cryptopay.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Connection to the Bitcoin Core node (JSON-RPC). */
@ConfigurationProperties("wallet.bitcoin")
public record BitcoinProperties(String rpcUrl, String rpcUser, String rpcPassword, Duration timeout) {

    public BitcoinProperties {
        timeout = timeout == null ? Duration.ofSeconds(5) : timeout;
    }

    @Override
    public String toString() {
        return "BitcoinProperties[rpcUrl=" + rpcUrl + ", rpcUser=" + rpcUser + ", rpcPassword=***]";
    }
}
