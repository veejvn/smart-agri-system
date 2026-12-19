package com.agriculture.common.core;

import java.util.List;

/**
 * Standard paginated list wrapper enforcing bounded page sizes.
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public PageResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static int clampPageSize(int requestedSize) {
        if (requestedSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requestedSize, MAX_PAGE_SIZE);
    }

    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalElements) {
        int safeSize = Math.max(1, size);
        int safePage = Math.max(0, page);
        int totalPages = totalElements <= 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        boolean hasNext = safePage + 1 < totalPages;
        return new PageResponse<>(items, safePage, safeSize, totalElements, totalPages, hasNext);
    }
}
