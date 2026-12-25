package com.backend.elearning.identity.model;

public record EmailChangeCodes(StudentSecret currentAddress, StudentSecret newAddress) {}
