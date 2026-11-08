package com.cryptopay.provider.bitcoin;

import com.cryptopay.config.properties.BitcoinProperties;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.WalletProviderContractTest;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * The real wallet: a Bitcoin Core node (regtest) in Docker, called through our provider over JSON-RPC.
 * Runs the same contract as the mock wallet.
 */
class BitcoinWalletProviderTest extends WalletProviderContractTest {

    private static final String RPC_USER = "test";
    private static final String RPC_PASSWORD = "test-password";

    @SuppressWarnings("resource")
    static final GenericContainer<?> BITCOIND = new GenericContainer<>("bitcoin/bitcoin:29.0")
            .withCommand(
                    "-regtest",
                    "-server",
                    "-rpcbind=0.0.0.0",
                    "-rpcallowip=0.0.0.0/0",
                    "-rpcuser=" + RPC_USER,
                    "-rpcpassword=" + RPC_PASSWORD,
                    "-fallbackfee=0.0002",
                    "-printtoconsole")
            .withExposedPorts(18443)
            .waitingFor(Wait.forLogMessage(".*init message: Done loading.*", 1))
            .withStartupTimeout(Duration.ofMinutes(2));

    private static BitcoinRpcClient rpc;
    private static WalletProvider provider;
    private static String minerAddress;

    @BeforeAll
    static void startNode() {
        BITCOIND.start();
        BitcoinProperties properties = new BitcoinProperties(
                "http://" + BITCOIND.getHost() + ":" + BITCOIND.getMappedPort(18443),
                RPC_USER,
                RPC_PASSWORD,
                Duration.ofSeconds(10));
        rpc = new BitcoinRpcClient(properties, RestClient.builder());
        provider = new BitcoinWalletProvider(properties, RestClient.builder());

        rpc.call("createwallet", List.of("miner"));
        minerAddress = rpc.callWallet("miner", "getnewaddress", List.of()).asText();
        mine(101); // coinbase coins can be spent only after 100 blocks
    }

    @AfterAll
    static void stopNode() {
        BITCOIND.stop();
    }

    @Override
    protected WalletProvider provider() {
        return provider;
    }

    @Override
    protected String createWallet(BigDecimal balance) {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        rpc.call("createwallet", List.of(name));
        if (balance.signum() > 0) {
            String address = rpc.callWallet(name, "getnewaddress", List.of()).asText();
            rpc.callWallet("miner", "sendtoaddress", Map.of("address", address, "amount", balance));
            mine(1);
        }
        return name;
    }

    @Override
    protected void confirmPendingTransactions() {
        mine(1);
    }

    private static void mine(int blocks) {
        rpc.call("generatetoaddress", List.of(blocks, minerAddress));
    }
}
