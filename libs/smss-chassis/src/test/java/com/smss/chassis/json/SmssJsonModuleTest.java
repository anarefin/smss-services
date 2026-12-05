package com.smss.chassis.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.chassis.api.CursorPage;
import com.smss.chassis.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;

/** smss-chassis#03 AC 6: money serialises as two-decimal strings and dates as ISO-8601 (§18.1). */
class SmssJsonModuleTest {

    record Repayment(Money amount, LocalDate valueDate, Instant postedAt, OffsetDateTime receivedAt, ZonedDateTime dueAt) {
    }

    record Amount(Money amount) {
    }

    private final JsonMapper mapper = JsonMapper.builder().addModule(new SmssJsonModule()).build();

    @Test
    void CH03_moneyAsTwoDecimalStringsAndDatesAsIso8601WithOffset() {
        Repayment r = new Repayment(
                Money.of(new BigDecimal("184600")),
                LocalDate.of(2026, 12, 5),
                Instant.parse("2026-12-05T07:30:00Z"),
                OffsetDateTime.of(2026, 12, 5, 10, 30, 0, 0, ZoneOffset.ofHours(3)),
                ZonedDateTime.of(2026, 12, 5, 10, 30, 0, 0, ZoneId.of("Africa/Dar_es_Salaam")));

        assertEquals("{\"amount\":\"184600.00\",\"valueDate\":\"2026-12-05\","
                + "\"postedAt\":\"2026-12-05T07:30:00Z\",\"receivedAt\":\"2026-12-05T07:30:00Z\","
                + "\"dueAt\":\"2026-12-05T07:30:00Z\"}", mapper.writeValueAsString(r));
    }

    @Test
    void CH03_moneyRoundTripsThroughItsStringForm() {
        Amount a = mapper.readValue("{\"amount\":\"0.50\"}", Amount.class);
        assertEquals(Money.of(new BigDecimal("0.50")), a.amount());
        assertEquals("{\"amount\":\"0.50\"}", mapper.writeValueAsString(a));
        assertEquals(Money.of(new BigDecimal("12.00")), mapper.readValue("{\"amount\":\"12\"}", Amount.class).amount());
    }

    @Test
    void CH03_moneyRefusesJsonNumbersAndMoreThanTwoDecimals() {
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"amount\":184600.00}", Amount.class));
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"amount\":\"1.005\"}", Amount.class));
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"amount\":\"abc\"}", Amount.class));
    }

    @Test
    void CH03_cursorPageUsesNextCursorWireName() {
        assertEquals("{\"items\":[\"a\"],\"next_cursor\":\"Yg\"}",
                mapper.writeValueAsString(new CursorPage<>(List.of("a"), "Yg")));
    }
}
