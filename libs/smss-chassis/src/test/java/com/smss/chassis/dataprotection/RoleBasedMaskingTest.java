package com.smss.chassis.dataprotection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smss.chassis.audit.AuditEntry;
import com.smss.chassis.auth.CallerIdentity;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** smss-chassis#14, FR-SHR-091: role-based masking of personal data in responses, audit records and logs. */
class RoleBasedMaskingTest {

    private static final UUID MFI = UUID.fromString("0192ab00-0000-7000-8000-00000000000a");
    private static final UUID OFFICER = UUID.fromString("0192ab00-0000-7000-8000-0000000000f1");
    private static final UUID OTHER_OFFICER = UUID.fromString("0192ab00-0000-7000-8000-0000000000f2");

    /** A response DTO as a service would write it: personal-data fields annotated, portfolio owner exposed. */
    record MemberView(UUID id, String memberNo, @PersonalData(PersonalDataKind.PHONE) String phone, UUID officerId)
            implements PortfolioScoped {
        @Override
        public UUID portfolioOfficerId() {
            return officerId;
        }
    }

    private static CallerIdentity caller(UUID subject, String... roles) {
        return new CallerIdentity(subject.toString(), "web-workspace", Set.of(roles), MFI);
    }

    private static JsonMapper mapper(Supplier<Optional<CallerIdentity>> caller) {
        Masker masker = Masker.of(MaskingPolicy.load());
        return JsonMapper.builder()
                .addModule(new PersonalDataModule(masker, PortfolioMembership.byOfficer(), caller))
                .build();
    }

    @Test
    void FR_SHR_091_fieldOfficerSeesFullPhoneInOwnPortfolioAndMaskedOutsideIt() {
        JsonMapper mapper = mapper(() -> Optional.of(caller(OFFICER, "field-officer")));

        MemberView own = new MemberView(UUID.randomUUID(), "M-001", "+255712345678", OFFICER);
        MemberView other = new MemberView(UUID.randomUUID(), "M-002", "+255712345678", OTHER_OFFICER);

        assertEquals("+255712345678", mapper.readTree(mapper.writeValueAsString(own)).get("phone").asString());
        assertEquals("+*********678", mapper.readTree(mapper.writeValueAsString(other)).get("phone").asString());
        assertEquals("M-002", mapper.readTree(mapper.writeValueAsString(other)).get("memberNo").asString());
    }

    /** Every personal-data kind on one response, owned by the caller. */
    record FullMemberView(
            @PersonalData(PersonalDataKind.NAME) String name,
            @PersonalData(PersonalDataKind.PHONE) String phone,
            @PersonalData(PersonalDataKind.NIDA_NUMBER) String nidaNumber,
            @PersonalData(PersonalDataKind.DATE_OF_BIRTH) LocalDate dateOfBirth,
            @PersonalData(PersonalDataKind.ADDRESS) String address,
            @PersonalData(PersonalDataKind.OTHER) String nextOfKin,
            UUID officerId) implements PortfolioScoped {
        @Override
        public UUID portfolioOfficerId() {
            return officerId;
        }
    }

    @Test
    void FR_SHR_091_sectorAnalystNeverSeesPersonalDataUnmasked() {
        FullMemberView member = new FullMemberView("Asha Mwakyusa", "+255712345678", "19900101-12345-00001-21",
                LocalDate.of(1990, 1, 1), "Plot 12, Mbeya", "Juma Mwakyusa", OFFICER);
        // Even holding a role that would see the phone, in the analyst's "own" portfolio.
        for (String[] roles : List.of(new String[] {"sector-analyst"},
                new String[] {"sector-analyst", "field-officer", "mfi-admin"})) {
            JsonMapper mapper = mapper(() -> Optional.of(caller(OFFICER, roles)));
            JsonNode json = mapper.readTree(mapper.writeValueAsString(member));
            for (String field : List.of("name", "phone", "nidaNumber", "dateOfBirth", "address", "nextOfKin")) {
                assertEquals(Masker.REDACTED, json.get(field).asString(), field + " for " + List.of(roles));
            }
        }
        Masker masker = Masker.of(MaskingPolicy.load());
        Viewer analyst = new Viewer(OFFICER, Set.of("sector-analyst", "field-officer"), true);
        for (PersonalDataKind kind : PersonalDataKind.values()) {
            assertEquals(Masker.REDACTED, masker.apply(kind, "+255712345678", analyst), kind.name());
        }
    }

    @Test
    void FR_SHR_091_callerWithoutTokenOrGrantSeesMaskedValuesAndNullStaysNull() {
        JsonMapper anonymous = mapper(Optional::empty);
        JsonNode json = anonymous.readTree(anonymous.writeValueAsString(new FullMemberView("Asha Mwakyusa",
                "+255 712 345 678", "19900101-12345-00001-21", LocalDate.of(1990, 1, 1), null, "x", OFFICER)));
        assertEquals("+*** *** *** 678", json.get("phone").asString());
        assertEquals("********-*****-***01-21", json.get("nidaNumber").asString());
        assertEquals(Masker.REDACTED, json.get("name").asString());
        assertEquals(Masker.REDACTED, json.get("dateOfBirth").asString());
        assertTrue(json.get("address").isNull());

        // An officer of the portfolio still sees only the phone in full (no rule for the other kinds).
        JsonMapper officer = mapper(() -> Optional.of(caller(OFFICER, "field-officer")));
        JsonNode own = officer.readTree(officer.writeValueAsString(new FullMemberView("Asha Mwakyusa",
                "+255712345678", "19900101-12345-00001-21", LocalDate.of(1990, 1, 1), null, "x", OFFICER)));
        assertEquals("+255712345678", own.get("phone").asString());
        assertEquals(Masker.REDACTED, own.get("name").asString());
        // A phone with no more digits than the visible suffix is redacted whole.
        assertEquals(Masker.REDACTED, Masker.of(MaskingPolicy.load()).apply(PersonalDataKind.PHONE, "123", Viewer.NOBODY));
        assertNull(Masker.of(MaskingPolicy.load()).apply(PersonalDataKind.PHONE, null, Viewer.NOBODY));
    }

    @Test
    void FR_SHR_091_maskingRulesAreConfigurationNotCode(@TempDir Path dir) throws Exception {
        // A service ships its own policy file: no Java change, same chassis code.
        Path file = dir.resolve(MaskingPolicy.SERVICE_RESOURCE);
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                role.branch-manager.*=FULL
                role.field-officer.NAME=OWN_PORTFOLIO
                visible-suffix.PHONE=2
                """);
        MaskingPolicy policy;
        try (URLClassLoader cl = new URLClassLoader(new URL[] {dir.toUri().toURL()}, null)) {
            policy = MaskingPolicy.load(cl);
        }
        Masker masker = Masker.of(policy);
        Viewer manager = new Viewer(OTHER_OFFICER, Set.of("branch-manager"), false);
        Viewer officerOwn = new Viewer(OFFICER, Set.of("field-officer"), true);
        Viewer officerOther = new Viewer(OFFICER, Set.of("field-officer"), false);
        assertEquals("19900101-12345-00001-21", masker.apply(PersonalDataKind.NIDA_NUMBER, "19900101-12345-00001-21", manager));
        assertEquals("Asha", masker.apply(PersonalDataKind.NAME, "Asha", officerOwn));
        assertEquals(Masker.REDACTED, masker.apply(PersonalDataKind.NAME, "Asha", officerOther));
        assertEquals("+**********78", masker.apply(PersonalDataKind.PHONE, "+255712345678", officerOther));
        // Defaults not overridden still hold: field officers keep own-portfolio phone, analysts see nothing.
        assertEquals("+255712345678", masker.apply(PersonalDataKind.PHONE, "+255712345678", officerOwn));
        assertEquals(Masker.REDACTED, masker.apply(PersonalDataKind.PHONE, "+255712345678",
                new Viewer(OFFICER, Set.of("sector-analyst", "branch-manager"), false)));
        // Without a service file, the chassis defaults apply.
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            assertEquals(MaskingAccess.MASKED, MaskingPolicy.load(empty).access(Set.of("branch-manager"), PersonalDataKind.NAME));
        }
        // Programmatic overrides (for example bound from Spring properties) work the same way.
        assertEquals(MaskingAccess.FULL, MaskingPolicy.defaults().with(Map.of("never-roles", "", "default", "full"))
                .access(Set.of("sector-analyst"), PersonalDataKind.PHONE));
        // A wrong rule fails fast instead of silently showing or hiding data.
        for (Map<String, String> bad : List.of(Map.of("role.field-officer.PHONES", "FULL"),
                Map.of("role.field-officer.PHONE", "SOMETIMES"), Map.of("rol.field-officer.PHONE", "FULL"),
                Map.of("role..PHONE", "FULL"), Map.of("visible-suffix.PHONE", "9"),
                Map.of("visible-suffix.PHONE", "three"))) {
            assertThrows(IllegalArgumentException.class, () -> MaskingPolicy.of(bad), bad.toString());
        }
    }

    @Test
    void FR_SHR_091_auditRecordsAndLogsApplyTheSameMasking() {
        Masker masker = Masker.of(MaskingPolicy.load());
        AuditEntry entry = new AuditEntry("member.updated", "member", "M-002",
                Map.of("phone", "+255712345678", "status", "ACTIVE"),
                Map.of("phone", "+255754000111", "dateOfBirth", LocalDate.of(1990, 1, 1), "status", "ACTIVE"),
                "10.0.0.7");
        AuditEntry masked = masker.maskAudit(entry, Map.of("phone", PersonalDataKind.PHONE,
                "dateOfBirth", PersonalDataKind.DATE_OF_BIRTH));
        assertEquals("+*********678", masked.before().get("phone"));
        assertEquals("+*********111", masked.after().get("phone"));
        assertEquals(Masker.REDACTED, masked.after().get("dateOfBirth"));
        assertEquals("ACTIVE", masked.after().get("status"));
        assertEquals("M-002", masked.entityId());

        // A DTO turned into audit values or log text by a forRecords mapper is masked like a response.
        JsonMapper records = JsonMapper.builder().addModule(PersonalDataModule.forRecords(masker)).build();
        String text = records.writeValueAsString(new MemberView(UUID.randomUUID(), "M-002", "+255712345678", OFFICER));
        assertTrue(text.contains("\"phone\":\"+*********678\""), text);

        // Log lines carry the same masked form, never the clear value.
        Logger logger = (Logger) LoggerFactory.getLogger("masking-test");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            logger.info("SMS to {} for {}", masker.loggable(PersonalDataKind.PHONE, "+255712345678"), "M-002");
        } finally {
            logger.detachAppender(appender);
        }
        String line = appender.list.getFirst().getFormattedMessage();
        assertEquals("SMS to +*********678 for M-002", line);
        assertFalse(line.contains("712345"));
    }
}
