package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.service.ParsedRow;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/**
 * Parser Excel: primera hoja, cabecera en import_profiles.header_row,
 * columnas resueltas con import_profiles.column_map. No toca base de datos.
 */
class ExcelParserServiceImplTest {

    private static final Map<String, String> COLUMNS = Map.of(
            "supplierCode", "A",
            "description", "B",
            "brand", "C",
            "referenceOem", "D",
            "vehicle", "E",
            "cost", "F",
            "piecesPerBundle", "G");

    private static final Object[] HEADER =
            {"CODIGO", "DESCRIPCION", "MARCA", "OEM", "VEHICULO", "COSTO", "PIEZAS"};

    private final ExcelParserServiceImpl parser = new ExcelParserServiceImpl();

    @Test
    void parsesValidRow() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-1", "Filtro aceite", "Toyota", "90915", "Corolla", 10.5, 12});

        assertThat(rows).hasSize(1);
        ParsedRow row = rows.getFirst();
        assertThat(row.rowNumber()).isEqualTo(2);
        assertThat(row.errorCodes()).isEmpty();
        assertThat(row.supplierCode()).isEqualTo("ABC-1");
        assertThat(row.description()).isEqualTo("Filtro aceite");
        assertThat(row.costOriginal()).isEqualByComparingTo("10.5");
        assertThat(row.piecesPerBundle()).isEqualTo(12);
    }

    /** PDM real: sin columna OEM. Un "" en reference_oem colisiona en master_products_ref_uk. */
    @Test
    void blankOptionalFieldsBecomeNull() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"PDM-9", "Bomba agua", null, null, null, 56.7, 1});

        ParsedRow row = rows.getFirst();
        assertThat(row.brand()).isNull();
        assertThat(row.referenceOem()).isNull();
        assertThat(row.compatibleVehicle()).isNull();
    }

    @Test
    void flagsMissingSupplierCode() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{null, "Sin codigo", null, null, null, 5, 1});

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().errorCodes())
                .containsExactly(ExcelParserServiceImpl.SUPPLIER_CODE_MISSING);
    }

    @Test
    void flagsMissingDescriptionAndInvalidCostTogether() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-2", null, null, null, null, "no-es-numero", null});

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().errorCodes())
                .containsExactly(
                        ExcelParserServiceImpl.DESCRIPTION_MISSING,
                        ExcelParserServiceImpl.COST_INVALID);
    }

    @Test
    void flagsDuplicateSupplierCodeIgnoringCase() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-1", "Primero", null, null, null, 3, 1},
                new Object[]{"abc-1", "Duplicado", null, null, null, 3, 1});

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).errorCodes()).isEmpty();
        assertThat(rows.get(1).errorCodes())
                .containsExactly(ExcelParserServiceImpl.DUPLICATE_SUPPLIER_CODE);
    }

    @Test
    void flagsInvalidPiecesAndFallsBackToOne() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-3", "Piezas malas", null, null, null, 3, "x"});

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().errorCodes())
                .containsExactly(ExcelParserServiceImpl.PIECES_INVALID);
        assertThat(rows.getFirst().piecesPerBundle()).isEqualTo(1);
    }

    @Test
    void blankPiecesDefaultToOneWithoutError() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-4", "Sin piezas", null, null, null, 3, null});

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().errorCodes()).isEmpty();
        assertThat(rows.getFirst().piecesPerBundle()).isEqualTo(1);
    }

    /** LISTA GENERAL real: 2968 filas traen "-" en PZAS P/B. */
    @Test
    void dashPiecesDefaultToOneWithoutError() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-7", "Guia cadena", null, null, null, 3, "-"});

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().errorCodes()).isEmpty();
        assertThat(rows.getFirst().piecesPerBundle()).isEqualTo(1);
    }

    @Test
    void skipsBlankRows() throws IOException {
        List<ParsedRow> rows = parse(
                new Object[]{"ABC-5", "Valida", null, null, null, 3, 1},
                new Object[]{null, null, null, null, null, null, null},
                new Object[]{"ABC-6", "Otra", null, null, null, 4, 2});

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(ParsedRow::rowNumber).containsExactly(2, 4);
    }

    /** PRODUCTOS PDM real: filas 1-13 son titulos; la cabecera esta en la 14. */
    @Test
    void readsHeaderFromConfiguredRow() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("PDM");
            for (int index = 0; index < 13; index++) {
                writeRow(sheet, index, new Object[]{"titulo " + index});
            }
            writeRow(sheet, 13, new Object[]{"CODIGO", "NOMBRE", "PRECIO", "MARCA"});
            writeRow(sheet, 14, new Object[]{"PDM-1", "Bomba agua", 56.7, "Toyota"});
            workbook.write(out);

            List<ParsedRow> rows = parser.parse(
                    out.toByteArray(),
                    Map.of("supplierCode", "A", "description", "B", "cost", "C", "brand", "D"),
                    14);

            assertThat(rows).hasSize(1);
            ParsedRow row = rows.getFirst();
            assertThat(row.rowNumber()).isEqualTo(15);
            assertThat(row.supplierCode()).isEqualTo("PDM-1");
            assertThat(row.costOriginal()).isEqualByComparingTo("56.7");
            assertThat(row.brand()).isEqualTo("Toyota");
            assertThat(row.errorCodes()).isEmpty();
        }
    }

    @Test
    void acceptsLegacyCostUsdKey() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("datos");
            writeRow(sheet, 0, new Object[]{"CODIGO", "DESCRIPCION", "COSTO"});
            writeRow(sheet, 1, new Object[]{"OLD-1", "Viejo", 7.5});
            workbook.write(out);

            List<ParsedRow> rows = parser.parse(
                    out.toByteArray(),
                    Map.of("supplierCode", "A", "description", "B", "costUsd", "C"),
                    1);

            assertThat(rows).hasSize(1);
            assertThat(rows.getFirst().costOriginal()).isEqualByComparingTo("7.5");
        }
    }

    @Test
    void rejectsColumnMapWithoutRequiredField() {
        Map<String, String> incomplete = Map.of("supplierCode", "A", "description", "B");

        assertThatThrownBy(() -> parser.parse(new byte[0], incomplete, 1))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cost");
    }

    @Test
    void rejectsInvalidHeaderRow() {
        assertThatThrownBy(() -> parser.parse(new byte[0], COLUMNS, 0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("header_row");
    }

    @Test
    void resolvesColumnLetters() {
        assertThat(ExcelParserServiceImpl.columnIndex("A")).isZero();
        assertThat(ExcelParserServiceImpl.columnIndex("G")).isEqualTo(6);
        assertThat(ExcelParserServiceImpl.columnIndex("AA")).isEqualTo(26);
        assertThat(ExcelParserServiceImpl.columnIndex("ab")).isEqualTo(27);
    }

    private List<ParsedRow> parse(Object[]... dataRows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("datos");
            writeRow(sheet, 0, HEADER);
            for (int index = 0; index < dataRows.length; index++) {
                writeRow(sheet, index + 1, dataRows[index]);
            }
            workbook.write(out);
            return parser.parse(out.toByteArray(), COLUMNS, 1);
        }
    }

    private static void writeRow(Sheet sheet, int index, Object[] values) {
        Row row = sheet.createRow(index);
        for (int column = 0; column < values.length; column++) {
            Object value = values[column];
            if (value == null) {
                continue;
            }
            if (value instanceof Number number) {
                row.createCell(column).setCellValue(number.doubleValue());
            } else {
                row.createCell(column).setCellValue(String.valueOf(value));
            }
        }
    }
}
