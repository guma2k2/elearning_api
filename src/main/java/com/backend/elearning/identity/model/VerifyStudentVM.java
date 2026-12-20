package com.backend.elearning.identity.model;

public record VerifyStudentVM (String email, String verificationCode, String type) {
}
