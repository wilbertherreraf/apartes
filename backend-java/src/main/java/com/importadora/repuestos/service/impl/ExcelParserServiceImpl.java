package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.service.ExcelParserService;
import com.importadora.repuestos.service.ParsedRow;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;

/**
 * Lee la primera hoja. La cabecera esta en import_profiles.header_row
 * (1 = primera fila); los datos empiezan en la fila siguiente.
 * Las columnas se resuelven con import_profiles.column_map.
 */
@Service
public class ExcelParserServiceImpl implements ExcelParserService {

    public static final String SUPPLIER_CODE_MISSING = "SUPPLIER_CODE_MISSING";
    public static final String DESCRIPTION_MISSING = "DESCRIPTION_MISSING";
    public static final String COST_INVALID = "COST_INVALID";
    public static final String PIECES_INVALID = "PIECES_INVALID";
    public static final String DUPLICATE_SUPPLIER_CODE = "DUPLICATE_SUPPLIER_CODE";
    public static final String ROW_UNPARSEABLE = "ROW_UNPARSEABLE";

    private static final List<String> REQUIRED_FIELDS =
            List.of("supplierCode", "description", "cost");

    /** Marcas de "no aplica" que traen las listas reales (p. ej. PZAS P/B = "-"). */
    private static final Set<String> PIECES_PLACEHOLDERS =
            Set.of("-", "—", "–", "N/A", "NA", ".", "S/D", "SD");

    @Override
    public List<ParsedRow> parse(byte[] content, Map<String, String> columnMap, int headerRow) {
        if (headerRow < 1) {
            throw new BusinessRuleException("header_row debe ser mayor o igual a 1");
        }
        Map<String, Integer> columns = resolveColumns(columnMap);

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessRuleException("El Excel no tiene hojas");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();

            List<ParsedRow> rows = new ArrayList<>();
            Set<String> seenCodes = new HashSet<>();

            // headerRow es 1-based: el indice 0-based de la primera fila de datos
            // es exactamente headerRow (cabecera en 1 -> datos desde indice 1).
            for (int index = headerRow; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null || isBlankRow(row, columns, formatter)) {
                    continue;
                }
                try {
                    rows.add(parseRow(row, index + 1, columns, formatter, seenCodes));
                } catch (RuntimeException ex) {
                    rows.add(new ParsedRow(
                            index + 1, null, null, null, null, null, null, null,
                            Map.of("error", String.valueOf(ex.getMessage())),
                            List.of(ROW_UNPARSEABLE)));
                }
            }
            return rows;
        } catch (IOException ex) {
            throw new BusinessRuleException("No se pudo leer el Excel: " + ex.getMessage());
        } catch (RuntimeException ex) {
            if (ex instanceof BusinessRuleException business) {
                throw business;
            }
            throw new BusinessRuleException("Archivo Excel inválido o protegido");
        }
    }

    private ParsedRow parseRow(
            Row row,
            int rowNumber,
            Map<String, Integer> columns,
            DataFormatter formatter,
            Set<String> seenCodes) {

        String supplierCode = text(row, columns.get("supplierCode"), formatter);
        String description = text(row, columns.get("description"), formatter);
        // Los campos opcionales vacios se guardan como NULL, no "": si quedan como
        // cadena vacia, el indice unico (lower(brand), lower(reference_oem)) colisiona
        // entre filas distintas del mismo proveedor.
        String brand = nullableText(row, columns.get("brand"), formatter);
        String referenceOem = nullableText(row, columns.get("referenceOem"), formatter);
        String vehicle = nullableText(row, columns.get("vehicle"), formatter);
        BigDecimal cost = decimal(row, columns.get("cost"), formatter);
        Integer pieces = pieces(row, columns.get("piecesPerBundle"), formatter);

        List<String> errors = new ArrayList<>();
        if (supplierCode.isEmpty()) {
            errors.add(SUPPLIER_CODE_MISSING);
        }
        if (description.isEmpty()) {
            errors.add(DESCRIPTION_MISSING);
        }
        if (cost == null || cost.signum() < 0) {
            errors.add(COST_INVALID);
        }
        if (pieces == null) {
            errors.add(PIECES_INVALID);
            pieces = 1;
        }
        if (!supplierCode.isEmpty() && !seenCodes.add(supplierCode.toUpperCase(Locale.ROOT))) {
            errors.add(DUPLICATE_SUPPLIER_CODE);
        }

        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("supplierCode", supplierCode);
        raw.put("description", description);
        raw.put("brand", brand);
        raw.put("referenceOem", referenceOem);
        raw.put("vehicle", vehicle);
        raw.put("cost", cost == null ? null : cost.toPlainString());
        raw.put("piecesPerBundle", pieces);

        return new ParsedRow(
                rowNumber, supplierCode, description, brand, vehicle, referenceOem,
                cost, pieces, raw, errors);
    }

    private Map<String, Integer> resolveColumns(Map<String, String> columnMap) {
        if (columnMap == null || columnMap.isEmpty()) {
            throw new BusinessRuleException("El perfil de importación no tiene column_map configurado");
        }
        // "costUsd" fue el nombre anterior a V3; se acepta para no romper perfiles viejos.
        Map<String, String> normalized = new LinkedHashMap<>(columnMap);
        if (!normalized.containsKey("cost") && normalized.containsKey("costUsd")) {
            normalized.put("cost", normalized.get("costUsd"));
        }
        for (String field : REQUIRED_FIELDS) {
            if (!normalized.containsKey(field)) {
                throw new BusinessRuleException("column_map sin campo obligatorio: " + field);
            }
        }
        Map<String, Integer> columns = new HashMap<>();
        normalized.forEach((field, letter) -> columns.put(field, columnIndex(letter)));
        return columns;
    }

    static int columnIndex(String letters) {
        if (letters == null || letters.isBlank()) {
            throw new BusinessRuleException("Columna vacía en column_map");
        }
        int index = 0;
        for (char c : letters.trim().toUpperCase(Locale.ROOT).toCharArray()) {
            if (c < 'A' || c > 'Z') {
                throw new BusinessRuleException("Columna inválida en column_map: " + letters);
            }
            index = index * 26 + (c - 'A' + 1);
        }
        return index - 1;
    }

    private boolean isBlankRow(Row row, Map<String, Integer> columns, DataFormatter formatter) {
        return columns.values().stream()
                .allMatch(index -> text(row, index, formatter).isEmpty());
    }

    private String text(Row row, Integer column, DataFormatter formatter) {
        if (column == null) {
            return "";
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            return "";
        }
        return formatter.formatCellValue(cell).trim();
    }

    private String nullableText(Row row, Integer column, DataFormatter formatter) {
        String value = text(row, column, formatter);
        return value.isEmpty() ? null : value;
    }

    private BigDecimal decimal(Row row, Integer column, DataFormatter formatter) {
        if (column == null) {
            return null;
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).setScale(4, RoundingMode.HALF_UP);
        }
        String value = formatter.formatCellValue(cell).trim().replace(",", ".");
        if (value.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(value).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** null = inválido (se marca PIECES_INVALID). Celda vacía o "no aplica" = 1. */
    private Integer pieces(Row row, Integer column, DataFormatter formatter) {
        if (column == null) {
            return 1;
        }
        String value = text(row, column, formatter);
        if (value.isEmpty() || PIECES_PLACEHOLDERS.contains(value.toUpperCase(Locale.ROOT))) {
            return 1;
        }
        try {
            int parsed = new BigDecimal(value.replace(",", ".")).intValueExact();
            return parsed > 0 ? parsed : null;
        } catch (ArithmeticException | NumberFormatException ex) {
            return null;
        }
    }
}
