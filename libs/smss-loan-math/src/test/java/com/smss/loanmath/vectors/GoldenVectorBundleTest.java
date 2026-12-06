package com.smss.loanmath.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInfo;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * smss-loan-math#01 AC 5 and 6: a JSON Schema for the golden-vector bundle is published with the
 * artifact, the bundle is versioned with the library, and this release carries TV-SCH-01 and
 * TV-EAR-01 exactly as stated in §15.1 and §15.6. Expected values below are copied from the SPEC
 * text, not from the bundle.
 */
class GoldenVectorBundleTest {

    private static final String VERSION = System.getProperty("smss.loanmath.version");

    @Test
    void LM01_bundleAndSchemaShipInsideTheJarAndMatchThePublishedContract() {
        assertNotNull(Bundle.class.getResource(LoanMathInfo.GOLDEN_VECTORS_RESOURCE));
        assertNotNull(Bundle.class.getResource(LoanMathInfo.GOLDEN_VECTORS_SCHEMA_RESOURCE));
        assertEquals(Bundle.fromContracts(), Bundle.fromClasspath(), "jar copy equals libs/smss-loan-math/contracts copy");
    }

    @Test
    void LM01_bundleIsValidAgainstItsSchema() {
        assertEquals(List.of(), Bundle.validate(Bundle.fromClasspath()));
    }

    @Test
    void LM01_schemaRejectsAVectorWithoutIdCapabilityOrShillingPrecision() {
        JsonNode bad = Bundle.JSON.readTree("""
                {"bundleSchema": "golden-vectors.schema.json", "library": {"artifact": "com.smss:smss-loan-math", "version": "0.1.0"},
                 "vectors": [{"id": "SCH-01", "capability": "SCHEDULE", "source": "x", "sinceVersion": "0.1.0",
                              "inputs": {"principal": 1000000.5}, "expected": {}}]}
                """);
        assertFalse(Bundle.validate(bad).isEmpty(), "bad id, missing description, unparsed money must fail");
    }

    @Test
    void LM01_bundleIsVersionedTogetherWithTheLibrary() {
        JsonNode bundle = Bundle.fromClasspath();
        assertEquals("com.smss:smss-loan-math", bundle.get("library").get("artifact").asString());
        assertEquals(VERSION, bundle.get("library").get("version").asString());
        assertEquals(VERSION, LoanMathInfo.version());
        Set<String> ids = new HashSet<>();
        for (JsonNode v : Bundle.vectors()) {
            assertTrue(ids.add(v.get("id").asString()), "duplicate vector id " + v.get("id"));
        }
    }

    @Test
    void LM01_TV_SCH_01_isCarriedExactlyAsStatedInSection15_1() {
        JsonNode v = Bundle.vector("TV-SCH-01");
        assertEquals("SCHEDULE", v.get("capability").asString());
        JsonNode in = v.get("inputs");
        assertEquals("1000000.00", in.get("principal").asString());
        assertEquals("0.360000", in.get("annualRate").asString());
        assertEquals("MONTHLY", in.get("periodBasis").asString());
        assertEquals("ANNUITY", in.get("method").asString());
        assertEquals(6, in.get("instalments").asInt());
        assertEquals("100.00", in.get("roundingUnit").asString());

        String[][] rows = {
            {"1", "30000.00", "154600.00", "184600.00", "845400.00"},
            {"2", "25362.00", "159238.00", "184600.00", "686162.00"},
            {"3", "20585.00", "164015.00", "184600.00", "522147.00"},
            {"4", "15664.00", "168936.00", "184600.00", "353211.00"},
            {"5", "10596.00", "174004.00", "184600.00", "179207.00"},
            {"6", "5376.00", "179207.00", "184583.00", "0.00"},
        };
        JsonNode lines = v.get("expected").get("lines");
        assertEquals(rows.length, lines.size());
        for (int i = 0; i < rows.length; i++) {
            JsonNode l = lines.get(i);
            assertEquals(Integer.parseInt(rows[i][0]), l.get("number").asInt());
            assertEquals(rows[i][1], l.get("interest").asString(), "interest " + rows[i][0]);
            assertEquals(rows[i][2], l.get("principal").asString(), "principal " + rows[i][0]);
            assertEquals(rows[i][3], l.get("instalment").asString(), "instalment " + rows[i][0]);
            assertEquals(rows[i][4], l.get("balanceAfter").asString(), "balance " + rows[i][0]);
        }
        assertEquals("184600.00", v.get("expected").get("instalmentAmount").asString());
        assertEquals("107583.00", v.get("expected").get("totalInterest").asString());
        assertEquals("1107583.00", v.get("expected").get("totalRepayable").asString());
    }

    @Test
    void LM01_TV_EAR_01_isCarriedExactlyAsStatedInSection15_6() {
        JsonNode v = Bundle.vector("TV-EAR-01");
        assertEquals("EAR", v.get("capability").asString());
        JsonNode in = v.get("inputs");
        assertEquals("TV-SCH-01", in.get("basedOn").asString());
        assertEquals("1000000.00", in.get("principal").asString());
        assertEquals("20000.00", in.get("feesDeductedAtPayout").asString());
        assertEquals("980000.00", in.get("netAmountReceived").asString());
        assertEquals(12, in.get("periodsPerYear").asInt());
        JsonNode flows = in.get("cashFlows");
        assertEquals(6, flows.size());
        for (int k = 0; k < 6; k++) {
            assertEquals(k + 1, flows.get(k).get("period").asInt());
            assertEquals(k < 5 ? "184600.00" : "184583.00", flows.get(k).get("amount").asString());
        }
        JsonNode out = v.get("expected");
        assertEquals("3.6129", out.get("periodicRatePercent").asString());
        assertEquals("43.35", out.get("nominalAnnualRatePercent").asString());
        assertEquals("53.10", out.get("effectiveAnnualRatePercent").asString());
    }
}
