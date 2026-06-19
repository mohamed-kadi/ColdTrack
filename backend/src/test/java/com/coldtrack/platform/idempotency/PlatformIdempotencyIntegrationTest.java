package com.coldtrack.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.testsupport.PostgresIntegrationSupport;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PlatformIdempotencyIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    private CommandIdempotencyService service;

    @Test
    void replaysCompletedResultForIdenticalRequestAndDoesNotRunCommandAgain() {
        AtomicInteger executions = new AtomicInteger();

        CommandIdempotencyService.ExecutionResult<TestResponse> first = service.execute(
                TENANT_ID,
                "TestCommand",
                "idem-1",
                Map.of("shipmentId", "s-1", "checksum", "abc"),
                TestResponse.class,
                () -> {
                    executions.incrementAndGet();
                    return new TestResponse("created");
                });
        CommandIdempotencyService.ExecutionResult<TestResponse> replay = service.execute(
                TENANT_ID,
                "TestCommand",
                "idem-1",
                Map.of("checksum", "abc", "shipmentId", "s-1"),
                TestResponse.class,
                () -> {
                    executions.incrementAndGet();
                    return new TestResponse("should-not-run");
                });

        assertThat(first.replayed()).isFalse();
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.response().value()).isEqualTo("created");
        assertThat(executions).hasValue(1);
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void rejectsSameKeyForDifferentRequestOrInProgressRequest() {
        service.execute(
                TENANT_ID,
                "TestCommand",
                "idem-2",
                Map.of("checksum", "abc"),
                TestResponse.class,
                () -> new TestResponse("created"));

        assertThatThrownBy(() -> service.execute(
                        TENANT_ID,
                        "TestCommand",
                        "idem-2",
                        Map.of("checksum", "different"),
                        TestResponse.class,
                        () -> new TestResponse("wrong")))
                .isInstanceOf(IdempotencyKeyConflictException.class)
                .hasMessageContaining("different request");

        String requestHash = service.hashRequest(Map.of("checksum", "blocked"));
        jdbcTemplate.update(
                "INSERT INTO platform_idempotency_keys "
                        + "(tenant_id, idempotency_key, command_type, request_hash, status, created_at, updated_at, expires_at) "
                        + "VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?, ?)",
                TENANT_ID,
                "idem-in-progress",
                "TestCommand",
                requestHash,
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plusSeconds(60)));

        assertThatThrownBy(() -> service.execute(
                        TENANT_ID,
                        "TestCommand",
                        "idem-in-progress",
                        Map.of("checksum", "blocked"),
                        TestResponse.class,
                        () -> new TestResponse("wrong")))
                .isInstanceOf(IdempotencyKeyConflictException.class)
                .hasMessageContaining("still in progress");
    }

    @Test
    void expiredRecordIsDeletedBeforeClaimingAgain() {
        String requestHash = service.hashRequest(Map.of("checksum", "expired"));
        Instant createdAt = Instant.now().minusSeconds(120);
        jdbcTemplate.update(
                "INSERT INTO platform_idempotency_keys "
                        + "(tenant_id, idempotency_key, command_type, request_hash, status, created_at, updated_at, expires_at) "
                        + "VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?, ?)",
                TENANT_ID,
                "idem-expired",
                "TestCommand",
                requestHash,
                Timestamp.from(createdAt),
                Timestamp.from(createdAt),
                Timestamp.from(createdAt.plusSeconds(1)));

        CommandIdempotencyService.ExecutionResult<TestResponse> result = service.execute(
                TENANT_ID,
                "TestCommand",
                "idem-expired",
                Map.of("checksum", "expired"),
                TestResponse.class,
                () -> new TestResponse("created-after-expiry"),
                Duration.ofDays(1));

        assertThat(result.replayed()).isFalse();
        assertThat(result.response().value()).isEqualTo("created-after-expiry");
        assertThat(countRows()).isEqualTo(1);
    }

    private int countRows() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM platform_idempotency_keys", Integer.class);
    }

    public record TestResponse(String value) {
    }
}
