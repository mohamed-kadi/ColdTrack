package com.coldtrack.platform.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommandIdempotencyService {

    private static final Duration DEFAULT_TTL = Duration.ofDays(30);

    private final CommandIdempotencyRepository repository;
    private final ObjectMapper objectMapper;
    private final ObjectMapper hashObjectMapper;

    public CommandIdempotencyService(CommandIdempotencyRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.hashObjectMapper = objectMapper.copy()
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    @Transactional
    public <T> ExecutionResult<T> execute(
            UUID tenantId,
            String commandType,
            String rawIdempotencyKey,
            Object requestFingerprint,
            Class<T> responseType,
            Supplier<T> command) {
        return execute(tenantId, commandType, rawIdempotencyKey, requestFingerprint, responseType, command, DEFAULT_TTL);
    }

    @Transactional
    public <T> ExecutionResult<T> execute(
            UUID tenantId,
            String commandType,
            String rawIdempotencyKey,
            Object requestFingerprint,
            Class<T> responseType,
            Supplier<T> command,
            Duration ttl) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (commandType == null || commandType.isBlank()) {
            throw new IllegalArgumentException("Command type is required");
        }
        if (responseType == null) {
            throw new IllegalArgumentException("Response type is required");
        }
        if (command == null) {
            throw new IllegalArgumentException("Command execution callback is required");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("Idempotency TTL must be positive");
        }

        IdempotencyKey idempotencyKey = IdempotencyKey.of(rawIdempotencyKey);
        String requestHash = hashRequest(requestFingerprint);
        Instant now = Instant.now();

        repository.deleteExpired(tenantId, idempotencyKey, now);
        if (repository.claim(tenantId, idempotencyKey, commandType, requestHash, now, now.plus(ttl))) {
            T response = command.get();
            repository.complete(tenantId, idempotencyKey, toJson(response), Instant.now());
            return new ExecutionResult<>(response, false);
        }

        CommandIdempotencyRecord existing = repository.find(tenantId, idempotencyKey)
                .orElseThrow(() -> new IdempotencyKeyConflictException("Idempotency key claim could not be resolved"));
        validateExistingRecord(commandType, requestHash, existing);

        if (existing.status() == CommandIdempotencyStatus.COMPLETED) {
            return new ExecutionResult<>(fromJson(existing.responsePayload(), responseType), true);
        }
        if (existing.status() == CommandIdempotencyStatus.IN_PROGRESS) {
            throw new IdempotencyKeyConflictException("Request with this idempotency key is still in progress");
        }
        throw new IdempotencyKeyConflictException("Request with this idempotency key previously failed");
    }

    public String hashRequest(Object requestFingerprint) {
        try {
            byte[] canonicalBytes = hashObjectMapper.writeValueAsBytes(requestFingerprint);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonicalBytes);
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize idempotency request fingerprint", exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private void validateExistingRecord(
            String commandType,
            String requestHash,
            CommandIdempotencyRecord existing) {
        if (!existing.commandType().equals(commandType)) {
            throw new IdempotencyKeyConflictException("Idempotency key was already used for another command");
        }
        if (!existing.requestHash().equals(requestHash)) {
            throw new IdempotencyKeyConflictException("Idempotency key was already used with a different request");
        }
    }

    private String toJson(Object response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize idempotent command response", exception);
        }
    }

    private <T> T fromJson(String responsePayload, Class<T> responseType) {
        try {
            return objectMapper.readValue(responsePayload, responseType);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize idempotent command response", exception);
        }
    }

    public record ExecutionResult<T>(T response, boolean replayed) {
    }
}
