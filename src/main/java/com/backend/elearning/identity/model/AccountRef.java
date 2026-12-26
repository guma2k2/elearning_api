package com.backend.elearning.identity.model;

import java.util.Locale;

/** Names one account. The id alone is not enough, because student 5 and staff user 5 are different accounts. */
public record AccountRef(AccountType type, Long id) {

    /** Such as {@code student:5}. */
    public String key() {
        return type.name().toLowerCase(Locale.ROOT) + ":" + id;
    }
}
