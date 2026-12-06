package com.smss.chassis.testing;

import com.networknt.schema.Error;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.resource.ClasspathResourceLoader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Producer-side contract tests for outbox events (smss-chassis#04): read the outbox rows a test wrote
 * back as §18.3 wire envelopes, and validate them against the producer's published JSON Schema.
 *
 * <pre>{@code
 * List<String> events = OutboxTestSupport.envelopes(tenantScopedDataSource, loanId.toString());
 * assertEquals(List.of(), OutboxTestSupport.schemaErrors(
 *         "https://smss.local/contracts/loan-servicing/events/RepaymentAllocated.json", events.getFirst()));
 * }</pre>
 *
 * <p>Schemas are read from the test classpath, never fetched (INT-005): a {@code $id} under
 * {@value #ID_PREFIX} resolves to {@code classpath:contracts/}, so put the
 * owners' {@code <pkg-dir>/contracts/} directories on the test resources as {@code contracts/<owner>/...}
 * (for example {@code services/loan-servicing/contracts/} as {@code contracts/loan-servicing/}).
 */
public final class OutboxTestSupport {

    /** Prefix of every contract schema {@code $id}. */
    public static final String ID_PREFIX = "https://smss.local/contracts/";

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12,
            b -> b.schemaLoader(l -> l
                    .fetchRemoteResources(false)
                    .resourceLoaders(r -> r.add(new ClasspathResourceLoader(OutboxTestSupport.class::getClassLoader)))
                    .schemaIdResolvers(r -> r.mapPrefix(ID_PREFIX, "classpath:contracts/"))));

    private OutboxTestSupport() {
    }

    /**
     * The outbox rows of {@code aggregateId} visible to the current tenant, in {@code aggregate_seq}
     * order, each as the §18.3 envelope JSON with its wire field names. Pass the service's
     * tenant-scoped {@code DataSource} and call inside {@code TenantContext.runAs}.
     */
    public static List<String> envelopes(DataSource tenantScoped, String aggregateId) {
        List<String> out = new ArrayList<>();
        try (Connection c = tenantScoped.getConnection();
                PreparedStatement ps = c.prepareStatement("""
                        SELECT id, event_type, event_version, mfi_id, source, aggregate_id, aggregate_seq,
                               occurred_at, value_date, correlation_id, payload::text
                        FROM outbox WHERE aggregate_id = ? ORDER BY aggregate_seq""")) {
            ps.setString(1, aggregateId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ObjectNode e = JSON.createObjectNode();
                    e.put("event_id", rs.getString(1));
                    e.put("event_type", rs.getString(2));
                    e.put("event_version", rs.getInt(3));
                    e.put("mfi_id", rs.getString(4));
                    e.put("source", rs.getString(5));
                    e.put("aggregate_id", rs.getString(6));
                    e.put("aggregate_seq", rs.getLong(7));
                    e.put("occurred_at", rs.getObject(8, OffsetDateTime.class).toInstant().toString());
                    LocalDate valueDate = rs.getObject(9, LocalDate.class);
                    e.put("value_date", valueDate == null ? null : valueDate.toString());
                    e.put("correlation_id", rs.getString(10));
                    e.set("payload", JSON.readTree(rs.getString(11)));
                    out.add(JSON.writeValueAsString(e));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        return out;
    }

    /** Validation errors of {@code json} against the schema with {@code $id} {@code schemaId}; empty when valid. */
    public static List<String> schemaErrors(String schemaId, String json) {
        JsonNode node = JSON.readTree(json);
        return REGISTRY.getSchema(SchemaLocation.of(schemaId)).validate(node).stream().map(Error::toString).toList();
    }
}
