package com.smss.chassis;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.resource.ClasspathResourceLoader;
import java.nio.file.Path;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Test helper: loads the published libs/smss-chassis/contracts/ schemas from disk (no network). */
final class Contracts {

    static final String ID_PREFIX = "https://smss.local/contracts/smss-chassis/";
    static final Path DIR = Path.of(System.getProperty("smss.chassis.contractsDir"));
    static final ObjectMapper JSON = new ObjectMapper();

    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12,
            b -> b.schemaLoader(l -> l
                    .fetchRemoteResources(false)
                    .resourceLoaders(r -> r.add(new ClasspathResourceLoader(Contracts.class::getClassLoader)))
                    .schemaIdResolvers(r -> r.mapPrefix(ID_PREFIX, "classpath:contracts/smss-chassis/"))));

    private Contracts() {
    }

    static Schema schema(String relativePath) {
        return REGISTRY.getSchema(SchemaLocation.of(ID_PREFIX + relativePath));
    }

    static JsonNode read(String relativePath) {
        return JSON.readTree(DIR.resolve(relativePath).toFile());
    }

    static List<Error> validate(String relativePath, String json) {
        return schema(relativePath).validate(JSON.readTree(json));
    }
}
