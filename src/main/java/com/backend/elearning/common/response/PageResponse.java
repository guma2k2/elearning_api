package com.backend.elearning.common.response;

import org.springframework.data.domain.Page;

import java.util.List;

public record PageResponse<T>(
        int pageNumber,
        int pageSize,
        int totalPages,
        long totalElements,
        List<T> content
) {
    public static <T> PageResponse<T> from(Page<?> page, List<T> content) {
        return new PageResponse<>(
                page.getNumber(),
                page.getSize(),
                page.getTotalPages(),
                page.getTotalElements(),
                content
        );
    }
}
