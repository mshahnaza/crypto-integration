package com.clientdata;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** The client records of this service, loaded from a JSON file (clients.file) at start. */
@Component
class ClientDirectory {

    private final Map<String, ClientProfile> clients;

    ClientDirectory(@Value("${clients.file}") Resource file, ObjectMapper json) {
        try (InputStream in = file.getInputStream()) {
            List<ClientProfile> list = json.readValue(in, new TypeReference<List<ClientProfile>>() {});
            this.clients = list.stream().collect(Collectors.toUnmodifiableMap(ClientProfile::id, Function.identity()));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read client file " + file, e);
        }
    }

    Optional<ClientProfile> find(String id) {
        return Optional.ofNullable(clients.get(id));
    }
}
