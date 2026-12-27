package com.backend.elearning.order.model;

/** {@code payableAmount} is the part of {@code unpaidAmount} from finished months. */
public record PayoutBalanceVM(Long unpaidAmount, Long payableAmount) {}
