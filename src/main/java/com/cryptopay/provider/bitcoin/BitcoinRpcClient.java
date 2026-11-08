package com.cryptopay.provider.bitcoin;

import com.cryptopay.config.properties.BitcoinProperties;
import com.cryptopay.exception.ProviderUnavailableException;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Minimal JSON-RPC client for Bitcoin Core ({@code bitcoind}).
 * Amounts are sent and read as exact decimals (never double), e.g. {@code 0.00010000}.
 * Technical details (host names, node messages) are only logged; exceptions carry messages that are safe
 * to show to API callers.
 */
public class BitcoinRpcClient {

    private static final Logger log = LoggerFactory.getLogger(BitcoinRpcClient.class);
    private static final Pattern WALLET_NAME = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final String UNAVAILABLE = "wallet node unavailable";

    private final RestClient restClient;
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    public BitcoinRpcClient(BitcoinProperties properties, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.restClient = builder.baseUrl(properties.rpcUrl())
                .requestFactory(factory)
                .defaultHeaders(h -> h.setBasicAuth(properties.rpcUser(), properties.rpcPassword()))
                .build();
    }

    /** Calls a node-level method (no wallet). */
    public JsonNode call(String method, Object params) {
        return send("/", method, params);
    }

    /** Calls a method in the context of one wallet ({@code /wallet/<name>}). */
    public JsonNode callWallet(String wallet, String method, Object params) {
        if (wallet == null || !WALLET_NAME.matcher(wallet).matches()) {
            throw new BitcoinRpcException(BitcoinRpcException.WALLET_NOT_FOUND, "invalid wallet name");
        }
        return send("/wallet/" + wallet, method, params);
    }

    private JsonNode send(String path, String method, Object params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "1.0");
        body.put("id", "cryptopay");
        body.put("method", method);
        body.put("params", params);

        RawResponse raw;
        try {
            byte[] json = mapper.writeValueAsBytes(body);
            raw = restClient
                    .post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json)
                    .exchange((request, response) -> new RawResponse(
                            response.getStatusCode().value(),
                            new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (RestClientException | IOException e) {
            log.warn("Bitcoin RPC {} failed: {}", method, e.toString());
            throw new ProviderUnavailableException(UNAVAILABLE, e);
        }
        if (raw == null) {
            throw new ProviderUnavailableException(UNAVAILABLE);
        }
        return parse(method, raw);
    }

    private JsonNode parse(String method, RawResponse raw) {
        if (raw.status() == 401 || raw.status() == 403) {
            log.error("Bitcoin node rejected the RPC credentials (HTTP {})", raw.status());
            throw new ProviderUnavailableException(UNAVAILABLE);
        }
        JsonNode root;
        try {
            root = mapper.readTree(raw.body());
        } catch (IOException e) {
            root = null;
        }
        if (root == null || root.isMissingNode()) {
            log.warn("Bitcoin RPC {} returned HTTP {} without JSON body", method, raw.status());
            throw new ProviderUnavailableException(UNAVAILABLE);
        }
        JsonNode error = root.path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            log.info(
                    "Bitcoin RPC {} error {}: {}",
                    method,
                    error.path("code").asInt(),
                    error.path("message").asText());
            throw new BitcoinRpcException(
                    error.path("code").asInt(), error.path("message").asText());
        }
        return root.path("result");
    }

    private record RawResponse(int status, String body) {}
}
