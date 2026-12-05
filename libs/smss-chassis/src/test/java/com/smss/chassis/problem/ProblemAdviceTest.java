package com.smss.chassis.problem;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smss.chassis.api.CursorPage;
import com.smss.chassis.api.CursorPageRequest;
import com.smss.chassis.api.IfMatch;
import com.smss.chassis.json.SmssJsonModule;
import com.smss.chassis.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.databind.json.JsonMapper;

/**
 * smss-chassis#03 AC 1-3, 5: a service that extends {@link ProblemAdvice} answers every error with
 * RFC 9457 application/problem+json, a stable code, a message in English or Kiswahili per caller, the
 * rule key and version when a rule blocked the request, and nothing internal.
 */
class ProblemAdviceTest {

    record LoanUpdate(@NotNull Money amount) {
    }

    @RestController
    static class SampleController {

        @GetMapping("/api/sample/v1/loans")
        CursorPage<String> list(@RequestParam(required = false) Integer limit, @RequestParam(required = false) String cursor) {
            CursorPageRequest page = CursorPageRequest.of(limit, cursor);
            return CursorPage.of(List.of("a", "b"), page, s -> s);
        }

        @GetMapping("/api/sample/v1/fail/{code}")
        String fail(@PathVariable String code) {
            throw new ApiProblemException(409, code);
        }

        @GetMapping("/api/sample/v1/rule")
        String rule() {
            throw ApiProblemException.ruleBlocked("LND-MAX-EXPOSURE", 3);
        }

        @GetMapping("/api/sample/v1/explicit")
        String explicit() {
            throw new ApiProblemException(new Problem("https://smss.local/problems/x", "Custom", 422,
                    "Custom detail", null, "CUSTOM_CODE", null, null));
        }

        @GetMapping("/api/sample/v1/sql")
        String sql() {
            throw new DataIntegrityViolationException(
                    "could not execute statement [insert into loan_servicing.loan (mfi_id, amount) values (?, ?)]",
                    new SQLException("ERROR: duplicate key value violates unique constraint \"loan_pkey\" in schema loan_servicing"));
        }

        @GetMapping("/api/sample/v1/boom")
        String boom() {
            throw new IllegalStateException("NullPointer in com.smss.loanservicing.service.LoanService at line 42");
        }

        @GetMapping("/api/sample/v1/race")
        String race() {
            throw new OptimisticLockingFailureException("Row was updated or deleted by another transaction [loan_servicing.loan#7]");
        }

        @PutMapping("/api/sample/v1/loans/{id}")
        LoanUpdate update(@PathVariable long id, @RequestHeader(name = IfMatch.HEADER, required = false) String ifMatch,
                          @Valid @RequestBody LoanUpdate body) {
            IfMatch.check(ifMatch, 4);
            return body;
        }

        @PostMapping("/api/sample/v1/loans")
        LoanUpdate create(@Valid @RequestBody LoanUpdate body) {
            return body;
        }
    }

    /** What a service writes: one line. */
    @RestControllerAdvice
    static class SampleAdvice extends ProblemAdvice {
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SampleController())
            .setControllerAdvice(new SampleAdvice())
            .setMessageConverters(new JacksonJsonHttpMessageConverter(
                    JsonMapper.builder().addModule(new SmssJsonModule()).build()))
            .build();

    private ResultActions problem(ResultActions r, int status, String code) throws Exception {
        return r.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SOD_VIOLATION", "RULE_BLOCKED", "INVALID_TRANSITION", "PERIOD_CLOSED",
            "IDEMPOTENCY_CONFLICT", "VERSION_CONFLICT"})
    void CH03_catalogueCodesLeaveAsProblemJsonWithStableCode(String code) throws Exception {
        problem(mvc.perform(get("/api/sample/v1/fail/" + code)), 409, code)
                .andExpect(jsonPath("$.instance").value("/api/sample/v1/fail/" + code));
    }

    @Test
    void CH03_messageIsInEnglishByDefaultAndInKiswahiliWhenTheCallerAsks() throws Exception {
        problem(mvc.perform(get("/api/sample/v1/fail/PERIOD_CLOSED")), 409, "PERIOD_CLOSED")
                .andExpect(jsonPath("$.title").value("Accounting period closed"))
                .andExpect(jsonPath("$.detail").value("The accounting period for this date is closed."));

        problem(mvc.perform(get("/api/sample/v1/fail/PERIOD_CLOSED").header("Accept-Language", "sw-TZ,sw;q=0.9,en;q=0.5")),
                409, "PERIOD_CLOSED")
                .andExpect(jsonPath("$.title").value("Kipindi cha uhasibu kimefungwa"))
                .andExpect(jsonPath("$.detail").value("Kipindi cha uhasibu cha tarehe hii kimefungwa."));

        problem(mvc.perform(get("/api/sample/v1/fail/PERIOD_CLOSED").header("Accept-Language", "fr-FR")), 409, "PERIOD_CLOSED")
                .andExpect(jsonPath("$.title").value("Accounting period closed"));
    }

    @Test
    void CH03_everyCatalogueCodeHasEnglishAndKiswahiliMessages() {
        ProblemMessages messages = new ProblemMessages();
        for (String code : List.of(ProblemCodes.SOD_VIOLATION, ProblemCodes.RULE_BLOCKED, ProblemCodes.INVALID_TRANSITION,
                ProblemCodes.PERIOD_CLOSED, ProblemCodes.IDEMPOTENCY_CONFLICT, ProblemCodes.VERSION_CONFLICT,
                ProblemCodes.IF_MATCH_REQUIRED, ProblemCodes.INVALID_PAGINATION, ProblemCodes.VALIDATION_FAILED,
                ProblemCodes.UNAUTHENTICATED, ProblemCodes.FORBIDDEN, ProblemCodes.NOT_FOUND,
                ProblemCodes.METHOD_NOT_ALLOWED, ProblemCodes.NOT_ACCEPTABLE, ProblemCodes.UNSUPPORTED_MEDIA_TYPE,
                ProblemCodes.RATE_LIMITED, ProblemCodes.REQUEST_REJECTED, ProblemCodes.INTERNAL_ERROR)) {
            Problem en = messages.complete(new Problem(null, null, 400, null, null, code, null, null),
                    ProblemMessages.ENGLISH, "K", 1);
            Problem sw = messages.complete(new Problem(null, null, 400, null, null, code, null, null),
                    ProblemMessages.KISWAHILI, "K", 1);
            org.junit.jupiter.api.Assertions.assertNotEquals(en.title(), sw.title(), code);
            org.junit.jupiter.api.Assertions.assertNotEquals(en.detail(), sw.detail(), code);
            org.junit.jupiter.api.Assertions.assertFalse(en.detail().contains("{"), code);
        }
    }

    @Test
    void CH03_ruleBlockedProblemCarriesRuleKeyAndVersion() throws Exception {
        problem(mvc.perform(get("/api/sample/v1/rule")), 422, "RULE_BLOCKED")
                .andExpect(jsonPath("$.rule_key").value("LND-MAX-EXPOSURE"))
                .andExpect(jsonPath("$.rule_version").value(3))
                .andExpect(jsonPath("$.detail").value(containsString("LND-MAX-EXPOSURE")));

        problem(mvc.perform(get("/api/sample/v1/rule").header("Accept-Language", "sw")), 422, "RULE_BLOCKED")
                .andExpect(jsonPath("$.rule_key").value("LND-MAX-EXPOSURE"))
                .andExpect(jsonPath("$.detail").value(containsString("kanuni LND-MAX-EXPOSURE")));
    }

    @Test
    void CH03_problemWithoutRuleHasNoRuleMembers() throws Exception {
        mvc.perform(get("/api/sample/v1/fail/SOD_VIOLATION"))
                .andExpect(jsonPath("$.rule_key").doesNotExist())
                .andExpect(jsonPath("$.rule_version").doesNotExist());
    }

    @Test
    void CH03_explicitTitleAndDetailAreKept() throws Exception {
        mvc.perform(get("/api/sample/v1/explicit"))
                .andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smss.local/problems/x"))
                .andExpect(jsonPath("$.title").value("Custom"))
                .andExpect(jsonPath("$.detail").value("Custom detail"))
                .andExpect(jsonPath("$.code").value("CUSTOM_CODE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/sample/v1/sql", "/api/sample/v1/boom"})
    void CH03_errorBodiesNeverContainStackTracesSqlOrSchemaNames(String path) throws Exception {
        problem(mvc.perform(get(path)), 500, "INTERNAL_ERROR")
                .andExpect(content().string(not(containsString("insert"))))
                .andExpect(content().string(not(containsString("loan_servicing"))))
                .andExpect(content().string(not(containsString("loan_pkey"))))
                .andExpect(content().string(not(containsString("constraint"))))
                .andExpect(content().string(not(containsString("com.smss"))))
                .andExpect(content().string(not(containsString("Exception"))))
                .andExpect(content().string(not(containsString("\tat "))))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
    }

    @Test
    void CH03_unreadableBodyDoesNotLeakParserOrClassNames() throws Exception {
        problem(mvc.perform(post("/api/sample/v1/loans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 1.005}")), 400, "VALIDATION_FAILED")
                .andExpect(content().string(not(containsString("com.smss"))))
                .andExpect(content().string(not(containsString("Money"))));
    }

    @Test
    void CH03_beanValidationFailureListsFieldsWithoutValues() throws Exception {
        problem(mvc.perform(post("/api/sample/v1/loans").contentType(MediaType.APPLICATION_JSON).content("{}")),
                400, "VALIDATION_FAILED")
                .andExpect(jsonPath("$.errors[0].field").value("amount"))
                .andExpect(jsonPath("$.errors[0].code").value("NotNull"));
    }

    @Test
    void CH03_staleIfMatchOnUpdateIsVersionConflict() throws Exception {
        String body = "{\"amount\":\"184600.00\"}";
        problem(mvc.perform(put("/api/sample/v1/loans/7").header("If-Match", "\"3\"")
                .contentType(MediaType.APPLICATION_JSON).content(body)), 412, "VERSION_CONFLICT");
        problem(mvc.perform(put("/api/sample/v1/loans/7").contentType(MediaType.APPLICATION_JSON).content(body)),
                428, "IF_MATCH_REQUIRED");
        mvc.perform(put("/api/sample/v1/loans/7").header("If-Match", "\"4\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("184600.00"));
    }

    @Test
    void CH03_concurrentUpdateLosingTheVersionRaceIsVersionConflict() throws Exception {
        problem(mvc.perform(get("/api/sample/v1/race")), 409, "VERSION_CONFLICT")
                .andExpect(content().string(not(containsString("loan_servicing"))));
    }

    @Test
    void CH03_limitAboveFiveHundredIsRejectedOverHttp() throws Exception {
        problem(mvc.perform(get("/api/sample/v1/loans").param("limit", "501")), 400, "INVALID_PAGINATION");
        problem(mvc.perform(get("/api/sample/v1/loans").param("limit", "abc")), 400, "VALIDATION_FAILED");
        mvc.perform(get("/api/sample/v1/loans").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.next_cursor").value("a"));
    }

    @Test
    void CH03_frameworkErrorsAlsoLeaveAsProblemJson() throws Exception {
        problem(mvc.perform(post("/api/sample/v1/rule")), 405, "METHOD_NOT_ALLOWED");
        problem(mvc.perform(post("/api/sample/v1/loans").contentType(MediaType.TEXT_PLAIN).content("x")),
                415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void CH03_moneyInResponsesIsATwoDecimalString() throws Exception {
        mvc.perform(post("/api/sample/v1/loans").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":\"5\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"amount\":\"5.00\"}", org.springframework.test.json.JsonCompareMode.STRICT));
        org.junit.jupiter.api.Assertions.assertEquals("5.00", Money.of(new BigDecimal("5")).toString());
    }
}
