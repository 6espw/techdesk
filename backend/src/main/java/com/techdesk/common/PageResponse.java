package com.techdesk.common;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Stable JSON shape for paginated results. Spring's {@code Page} implementation is not
 * meant to be serialised directly, so every list endpoint returns this record instead.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
