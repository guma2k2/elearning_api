package com.backend.elearning.common.util;

import java.text.Normalizer;
import java.util.Locale;

public class ConvertTitleToSlug {

    /** Only a-z, 0-9 and single hyphens. Empty when the title has no letter or digit that fits. */
    public static String convertTitleToSlug(String title) {
        // The accents of Vietnamese letters can be split off, but "đ" is a letter of its own.
        String withoutAccents = Normalizer.normalize(
                        title.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return withoutAccents.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }
}
