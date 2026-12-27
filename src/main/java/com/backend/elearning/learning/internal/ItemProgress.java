package com.backend.elearning.learning.internal;

import java.time.LocalDateTime;

/** What is saved for one lecture or quiz. Quizzes have no position, so it is 0 for them. */
public record ItemProgress(Long itemId, boolean finished, int watchingSecond, LocalDateTime accessTime) {}
