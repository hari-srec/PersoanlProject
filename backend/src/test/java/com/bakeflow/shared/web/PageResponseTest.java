package com.bakeflow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void mapsContentAndMetadata() {
        PageResponse<String> page =
                PageResponse.of(new PageImpl<>(List.of(1, 2), PageRequest.of(1, 2), 5), n -> "#" + n);

        assertThat(page.content()).containsExactly("#1", "#2");
        assertThat(page.page()).isEqualTo(new PageResponse.PageMetadata(1, 2, 5, 3));
    }
}
