package com.bookworm.bookstore.common.util;

import java.text.Normalizer;
import java.util.Locale;

/** {@code slugify("The Art of Focus") → "the-art-of-focus"}; apostrophes are dropped ("Collector's" → "collectors"). */
public final class SlugUtil {

    private SlugUtil() {
    }

    public static String slugify(String input) {
        if (input == null) {
            return "";
        }
        String s = Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.toLowerCase(Locale.ROOT)
                .replaceAll("['’`]", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        return s;
    }
}
