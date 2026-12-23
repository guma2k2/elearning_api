package com.backend.elearning.common.response;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResponse<T>(int pageNumber, int pageSize, int totalPages, long totalElements, List<T> content) {
    public static <T> PageResponse<T> from(Page<?> page, List<T> content) {
        return new PageResponse<>(
                page.getNumber(), page.getSize(), page.getTotalPages(), page.getTotalElements(), content);
    }
}
