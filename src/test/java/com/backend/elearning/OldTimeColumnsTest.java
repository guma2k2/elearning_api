package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Runs the same tests on a database from before spec 017, whose times have no time zone. */
@Import(OldTimeColumnsTest.OldColumns.class)
class OldTimeColumnsTest extends TimeZoneReportTest {

    @Test
    void theColumnsHaveNoTimeZone() {
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from information_schema.columns where table_schema = 'public' and data_type = 'timestamp with time zone'",
                        Integer.class))
                .isZero();
    }

    /** Every class of tests with its own configuration has its own database. */
    @TestConfiguration
    static class OldColumns {

        @Bean
        ApplicationRunner changeTheColumns(JdbcTemplate jdbcTemplate) {
            return _ -> jdbcTemplate.execute("""
                    do $$
                    declare found record;
                    begin
                        for found in
                            select table_name, column_name from information_schema.columns
                            where table_schema = 'public' and data_type = 'timestamp with time zone'
                        loop
                            execute format(
                                'alter table %I alter column %I type timestamp(6) using %I at time zone ''UTC''',
                                found.table_name, found.column_name, found.column_name);
                        end loop;
                    end $$""");
        }
    }
}
