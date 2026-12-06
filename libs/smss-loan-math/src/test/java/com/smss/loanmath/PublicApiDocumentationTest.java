package com.smss.loanmath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * smss-loan-math#01 AC 2: the public API is documented: libs/smss-loan-math/contracts/public-api.md has
 * a row per §15 capability and lists every public type exactly once with its stability and
 * delivering ticket.
 */
class PublicApiDocumentationTest {

    private static final Path DOC = Path.of(System.getProperty("smss.loanmath.contractsDir")).resolve("public-api.md");

    @Test
    void LM01_everyPublicTypeDeclaresItsStability() {
        List<String> missing = PublicApi.apiTypes().stream()
                .filter(c -> c.getAnnotation(Api.class) == null && c.getEnclosingClass() == null)
                .map(Class::getName).toList();
        assertEquals(List.of(), missing, "public types without @Api");
        List<String> noTicket = PublicApi.apiTypes().stream()
                .filter(c -> c.getAnnotation(Api.class) != null)
                .filter(c -> c.getAnnotation(Api.class).stability() == Stability.UNIMPLEMENTED
                        && !c.getAnnotation(Api.class).ticket().matches("smss-loan-math#\\d{2}"))
                .map(Class::getName).toList();
        assertEquals(List.of(), noTicket, "UNIMPLEMENTED types must name the delivering ticket");
    }

    @Test
    void LM01_documentationHasARowPerSection15Capability() throws IOException {
        String doc = Files.readString(DOC);
        List<String> missing = new ArrayList<>();
        for (String s : List.of("15.1", "15.2", "15.3", "15.4", "15.5", "15.6", "15.7", "15.8")) {
            if (doc.lines().noneMatch(l -> l.startsWith("| " + s + " "))) {
                missing.add(s);
            }
        }
        assertEquals(List.of(), missing, "§15 capabilities without a row in public-api.md");
    }

    @Test
    void LM01_documentationListsEveryPublicTypeOnceWithItsStability() throws IOException {
        List<String> rows = Files.readString(DOC).lines().filter(l -> l.startsWith("|")).toList();
        List<String> problems = new ArrayList<>();
        for (Class<?> c : PublicApi.apiTypes()) {
            Api api = c.getAnnotation(Api.class);
            String name = "`" + c.getName() + "`";
            List<String> matching = rows.stream().filter(r -> r.contains(name)).toList();
            if (matching.size() != 1) {
                problems.add(name + " appears in " + matching.size() + " table rows");
            } else if (!matching.getFirst().contains("| " + api.stability() + " |")) {
                problems.add(name + " row does not state " + api.stability());
            } else if (!api.ticket().isEmpty() && !matching.getFirst().contains(api.ticket())) {
                problems.add(name + " row does not name " + api.ticket());
            }
        }
        assertEquals(List.of(), problems);
        assertTrue(Files.readString(DOC).contains("NotYetImplementedException"));
    }
}
