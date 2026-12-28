package com.backend.elearning.order.model;

import org.jspecify.annotations.Nullable;

/** The bank account is null when the instructor saved none. */
public interface PayoutDueProjection {

    Long getInstructorId();

    String getFirstName();

    String getLastName();

    String getEmail();

    long getAmount();

    long getEarningCount();

    @Nullable
    String getBankName();

    @Nullable
    String getAccountNumber();

    @Nullable
    String getAccountName();
}
