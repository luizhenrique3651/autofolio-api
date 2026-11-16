package com.autofolio.shared.web;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * Página de resultados devolvida pela API, sem expor o {@code Page} do Spring Data.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    /**
     * Copia a lista: o record é público e não pode expor nem aceitar lista mutável de fora.
     */
    public PageResponse {
        content = List.copyOf(content);
    }

    /**
     * Converte a página do Spring Data, mapeando cada item para o DTO.
     */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
