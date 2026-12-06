package com.abgl.dms.reports;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReportSqlValidatorTest {

    @Test
    void acceptsSelectAndReadOnlyCteQueries() {
        assertEquals("SELECT code, value FROM lookup", ReportSqlValidator.requireReadOnlySelect(
                " SELECT code, value FROM lookup "));
        assertEquals("WITH lookup AS (SELECT 1) SELECT code, value FROM lookup",
                ReportSqlValidator.requireReadOnlySelect(
                        "WITH lookup AS (SELECT 1) SELECT code, value FROM lookup"));
    }

    @Test
    void rejectsMutationMultipleStatementsCommentsAndSideEffectFunctions() {
        assertThrows(IllegalStateException.class,
                () -> ReportSqlValidator.requireReadOnlySelect("DELETE FROM lookup"));
        assertThrows(IllegalStateException.class,
                () -> ReportSqlValidator.requireReadOnlySelect("SELECT 1; SELECT 2"));
        assertThrows(IllegalStateException.class,
                () -> ReportSqlValidator.requireReadOnlySelect("SELECT code -- comment\n FROM lookup"));
        assertThrows(IllegalStateException.class,
                () -> ReportSqlValidator.requireReadOnlySelect("SELECT pg_sleep(10)"));
        assertThrows(IllegalStateException.class,
                () -> ReportSqlValidator.requireReadOnlySelect("SELECT set_config('statement_timeout', '0', true)"));
    }
}
