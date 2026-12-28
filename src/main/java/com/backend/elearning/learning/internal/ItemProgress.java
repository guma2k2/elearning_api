package com.backend.elearning.learning.internal;

import java.time.Instant;

/** What is saved for one lecture or quiz. Quizzes have no position, so it is 0 for them. */
public record ItemProgress(Long itemId, boolean finished, int watchingSecond, Instant accessTime) {}
