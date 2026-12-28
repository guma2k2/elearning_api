package com.backend.elearning.identity.model;

import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.common.validation.SupportedLanguage;

/**
 * Email and password are here only so that a request that still sends them can be rejected. A missing name, time
 * zone or language keeps the saved one.
 */
public record StudentPutVM(
        Long id,
        String email,
        String firstName,
        String lastName,
        String password,
        String gender,
        String photo,
        Integer day,
        Integer month,
        Integer year,
        @KnownTimeZone String timezone,
        @SupportedLanguage String language) {}
