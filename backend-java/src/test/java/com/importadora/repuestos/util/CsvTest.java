package com.importadora.repuestos.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CsvTest {

    @Test
    void startsWithBomAndUsesSemicolonAndCrlf() {
        String csv = Csv.render(List.of("a", "b"), List.of(List.of("1", "2")));

        assertThat(csv).startsWith("\uFEFFa;b\r\n1;2\r\n");
    }

    @Test
    void escapesQuotesAndSeparators() {
        String csv = Csv.render(
                List.of("valor"),
                List.of(List.of("A;B"), List.of("dice \"ok\"")));

        assertThat(csv).contains("\"\"");
        assertThat(csv).contains("\"A;B\"");
        assertThat(csv).contains("\"dice \"\"ok\"\"\"");
    }

    @Test
    void nullBecomesEmptyCell() {
        String csv = Csv.render(List.of("a", "b"), List.of(java.util.Arrays.asList("1", null)));

        assertThat(csv).endsWith("1;\r\n");
    }
}
