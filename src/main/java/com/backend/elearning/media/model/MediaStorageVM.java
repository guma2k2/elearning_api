package com.backend.elearning.media.model;

/** {@code usedBytes} leaves out images and files from before their sizes were saved (spec 019). */
public record MediaStorageVM(int maxTotalGb, int maxVideoMb, long usedBytes) {}
