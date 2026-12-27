package com.backend.elearning.order.api;

import java.time.LocalDate;

public record DailyRevenueDto(LocalDate date, long total) {}
