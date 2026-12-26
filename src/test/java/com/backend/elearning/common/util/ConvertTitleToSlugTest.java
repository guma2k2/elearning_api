package com.backend.elearning.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConvertTitleToSlugTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Lập trình C#/.NET            | lap-trinh-c-net
            Đường dẫn                    | duong-dan
            HTML/CSS cho người mới 2023  | html-css-cho-nguoi-moi-2023
            '  Spring   Boot!  '         | spring-boot
            --Spring_Boot--              | spring-boot
            ỦY BAN NHÂN DÂN              | uy-ban-nhan-dan
            '###'                        | ''
            日本語                        | ''
            """)
    void onlyLettersDigitsAndSingleHyphensAreLeft(String title, String slug) {
        assertThat(ConvertTitleToSlug.convertTitleToSlug(title)).isEqualTo(slug);
    }
}
