package com.vetmanager.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ValidationProbe())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void reportsInvalidFieldsWithoutEchoingRejectedInput() throws Exception {
        mvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":""}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDACION_FALLIDA"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @Test
    void distinguishesMalformedJson() throws Exception {
        mvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test void integrityDoesNotLeakSqlOrRejectedValues()throws Exception{mvc.perform(post("/test/integrity")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICTO_INTEGRIDAD")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("PRIVATE_SQL"))));}
    @Test void staleAndDeadlockConflictsRemainReviewable()throws Exception{mvc.perform(post("/test/concurrency")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICTO_CONCURRENCIA"));}
    @Test void methodInputViolationsAre422WithoutEchoingInput()throws Exception{mvc.perform(post("/test/constraint")).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());}
    @Test void invalidReturnRemainsServerError()throws Exception{mvc.perform(post("/test/return-invalid")).andExpect(status().isInternalServerError());}

    @Test void mysqlCheckViolationIsConflictButSqlBugsRemain500()throws Exception{mvc.perform(post("/test/mysql-check")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICTO_INTEGRIDAD"));mvc.perform(post("/test/sql-bug")).andExpect(status().isInternalServerError());}

    @RestController
    @TestComponent
    static class ValidationProbe {

        @PostMapping("/test/mysql-check") void check(){throw new org.springframework.jdbc.UncategorizedSQLException("write","PRIVATE_SQL",new java.sql.SQLException("Check violated","HY000",3819));}
        @PostMapping("/test/sql-bug") void bug(){throw new org.springframework.jdbc.UncategorizedSQLException("read","PRIVATE_SQL",new java.sql.SQLException("Unknown column","42S22",1054));}
        @PostMapping("/test/integrity") void integrity(){throw new org.springframework.dao.DataIntegrityViolationException("PRIVATE_SQL invalid FK");}
        @PostMapping("/test/concurrency") void concurrency(){throw new org.springframework.dao.CannotAcquireLockException("PRIVATE_SQL deadlock");}
        @PostMapping("/test/constraint") void constraint(){try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){throw new jakarta.validation.ConstraintViolationException(factory.getValidator().validate(new Input("")));}}
        @jakarta.validation.constraints.NotNull public String invalidReturn(){return null;}
        @PostMapping("/test/return-invalid") void invalidResponse()throws Exception{try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){throw new jakarta.validation.ConstraintViolationException(factory.getValidator().forExecutables().validateReturnValue(this,getClass().getMethod("invalidReturn"),null));}}

        @PostMapping("/test/validation")
        Input validate(@Valid @RequestBody Input input) {
            return input;
        }
    }

    record Input(@NotBlank String name) {
    }
}
