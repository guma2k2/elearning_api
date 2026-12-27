package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

/** Admins view and change the part of a sale that instructors get (spec 013, part A). */
class RevenueShareTest extends PayoutApiTest {

    @Test
    void withoutARowTheShareIs50() throws Exception {
        assertThat(PayoutApiTest.<Map<String, Object>>data(view(SHARE, admin)))
                .isEqualTo(Map.of("instructor_percent", 50));

        assertThat(count("setting")).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 70, 100})
    void aChangeIsSavedWithTheAdminWhoMadeIt(int percent) throws Exception {
        Map<String, Object> share = Map.of("instructor_percent", percent);

        assertThat(PayoutApiTest.<Map<String, Object>>data(changeShare(percent)))
                .isEqualTo(share);

        assertThat(PayoutApiTest.<Map<String, Object>>data(view(SHARE, admin))).isEqualTo(share);
        assertThat(jdbcTemplate.queryForObject(
                        "select updated_by from setting where key = 'REVENUE_SHARE'", Long.class))
                .isEqualTo(adminId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "101", "50.5", "null", "\"half\""})
    void otherValuesAreRefused(String percent) throws Exception {
        expectError(changeShare(percent), "400", ErrorCode.BAD_REQUEST);
        expectError(send(put(SHARE), "{}", admin), "400", ErrorCode.BAD_REQUEST);

        assertThat(count("setting")).isZero();
    }

    @Test
    void onlyAdminsCanViewAndChange() throws Exception {
        expectOnlyFor("ADMIN", HttpMethod.GET, SHARE, "");
        expectOnlyFor("ADMIN", HttpMethod.PUT, SHARE, "{\"instructor_percent\": 60}");

        assertThat(count("setting")).isZero();
    }
}
