package com.backend.elearning.common.language;

import java.util.List;

/** Words of the system that can be translated later. As a string they are English, for the logs. */
public record Phrase(String key, String english, List<Object> args) {

    public static Phrase of(String key, String english, Object... args) {
        return new Phrase(key, english, List.of(args));
    }

    /** Such as "image, description, price". */
    public static Phrase listOf(List<Phrase> phrases) {
        return phrases.stream()
                .reduce((first, second) -> of("phrase.list", "%s, %s", first, second))
                .orElseThrow();
    }

    /** Such as "contain a number, an uppercase letter and a special character". */
    public static Phrase sentenceOf(List<Phrase> phrases) {
        if (phrases.size() == 1) {
            return phrases.getFirst();
        }
        return of("phrase.and", "%s and %s", listOf(phrases.subList(0, phrases.size() - 1)), phrases.getLast());
    }

    @Override
    public String toString() {
        return args.isEmpty() ? english : english.formatted(args.toArray());
    }
}
