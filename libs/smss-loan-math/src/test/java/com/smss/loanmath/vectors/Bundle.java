package com.smss.loanmath.vectors;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.resource.ClasspathResourceLoader;
import com.smss.loanmath.LoanMathInfo;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Test helper: the golden-vector bundle and its schema, as shipped in the jar and in contracts/. */
final class Bundle {

    static final String SCHEMA_ID = "https://smss.local/contracts/smss-loan-math/golden-vectors.schema.json";
    static final Path CONTRACTS = Path.of(System.getProperty("smss.loanmath.contractsDir"));
    static final ObjectMapper JSON = new ObjectMapper();

    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12,
            b -> b.schemaLoader(l -> l
                    .fetchRemoteResources(false)
                    .resourceLoaders(r -> r.add(new ClasspathResourceLoader(Bundle.class::getClassLoader)))
                    .schemaIdResolvers(r -> r.mapPrefix(SCHEMA_ID, "classpath:META-INF/smss-loan-math/golden-vectors.schema.json"))));

    private Bundle() {
    }

    /** The bundle from the jar's classpath resource (what consumers of the artifact get). */
    static JsonNode fromClasspath() {
        try (InputStream in = Bundle.class.getResourceAsStream(LoanMathInfo.GOLDEN_VECTORS_RESOURCE)) {
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The bundle as published in libs/smss-loan-math/contracts/ (the downloadable artifact's file). */
    static JsonNode fromContracts() {
        return JSON.readTree(CONTRACTS.resolve("golden-vectors.json").toFile());
    }

    static Schema schema() {
        return REGISTRY.getSchema(SchemaLocation.of(SCHEMA_ID));
    }

    static List<Error> validate(JsonNode bundle) {
        return schema().validate(bundle);
    }

    static JsonNode vector(String id) {
        for (JsonNode v : fromClasspath().get("vectors")) {
            if (v.get("id").asString().equals(id)) {
                return v;
            }
        }
        throw new AssertionError("vector " + id + " not in bundle");
    }

    static List<JsonNode> vectors() {
        List<JsonNode> all = new ArrayList<>();
        fromClasspath().get("vectors").forEach(all::add);
        return all;
    }
}
