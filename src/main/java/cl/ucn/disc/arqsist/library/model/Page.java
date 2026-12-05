/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library.model;

import java.util.List;

/**
 * Generic paginated response wrapper.
 *
 * @param items      The items in the current page.
 * @param page       The 1-based page number.
 * @param size       The maximum number of items per page.
 * @param total      The total number of items across all pages.
 * @param totalPages The total number of pages.
 * @param <T>        The type of items in the page.
 */
public record Page<T>(
        List<T> items,
        int page,
        int size,
        long total,
        int totalPages
) {
    public static <T> Page<T> of(List<T> items, int page, int size, long total) {
        int totalPages = (int) Math.ceil((double) total / size);
        return new Page<>(items, page, size, total, totalPages);
    }
}