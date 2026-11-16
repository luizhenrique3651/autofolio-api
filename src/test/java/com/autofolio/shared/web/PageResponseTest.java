package com.autofolio.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@DisplayName("Testes Unitários - PageResponse")
class PageResponseTest {

    @Test
    @DisplayName("Copia a lista: alterar a original não muda o content, e o content é imutável")
    void shouldCopyContent() {
        var source = new ArrayList<>(List.of("a", "b"));

        var response = new PageResponse<>(source, 0, 12, 2, 1);
        source.add("c");

        assertThat(response.content()).containsExactly("a", "b");
        assertThatThrownBy(() -> response.content().add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("from() mapeia os itens e copia os metadados da página")
    void shouldMapPage() {
        var page = new PageImpl<>(List.of(1, 2), PageRequest.of(1, 2), 5);

        var response = PageResponse.from(page, n -> "n" + n);

        assertThat(response.content()).containsExactly("n1", "n2");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
    }
}
