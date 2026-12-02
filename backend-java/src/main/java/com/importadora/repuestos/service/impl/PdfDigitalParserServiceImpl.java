package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.service.ParsedRow;
import com.importadora.repuestos.service.PdfDigitalParserService;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

@Service
public class PdfDigitalParserServiceImpl implements PdfDigitalParserService {

    private static final Pattern PRODUCT_LINE = Pattern.compile(
            "^\\s*(\\d+)\\s+(\\S+)\\s+(.+?)\\s+(\\S+)\\s+(\\d+)\\s+"
                    + "\\$([\\d,]+\\.\\d{2})\\s+\\$([\\d,]+\\.\\d{2})\\s*$");

    @Override
    public List<ParsedRow> parse(byte[] content) {
        if (content == null || content.length == 0) {
            throw new BusinessRuleException("El archivo PDF está vacío");
        }

        try (PDDocument document = Loader.loadPDF(content)) {
            String text = new PDFTextStripper().getText(document);
            if (text.isBlank()) {
                throw new BusinessRuleException(
                        "El PDF no contiene texto seleccionable; no se admiten documentos escaneados");
            }
            List<ParsedRow> rows = parseProductLines(text);
            if (rows.isEmpty()) {
                throw new BusinessRuleException(
                        "No se encontraron productos con el formato PDF digital esperado");
            }
            return rows;
        } catch (IOException ex) {
            throw new BusinessRuleException("No se pudo leer el PDF digital: " + ex.getMessage());
        }
    }

    private List<ParsedRow> parseProductLines(String text) {
        List<ParsedRow> rows = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();

        for (String line : text.lines().toList()) {
            Matcher matcher = PRODUCT_LINE.matcher(line);
            if (!matcher.matches()) {
                continue;
            }

            int rowNumber = rows.size() + 1;
            String supplierCode = matcher.group(2).strip();
            String description = matcher.group(3).strip();
            String brand = matcher.group(4).strip();
            BigDecimal cost = decimal(matcher.group(6));
            BigDecimal lineTotal = decimal(matcher.group(7));
            List<String> errors = new ArrayList<>();
            if (description.isEmpty()) {
                errors.add(ExcelParserServiceImpl.DESCRIPTION_MISSING);
            }
            if (!seenCodes.add(supplierCode.toUpperCase(Locale.ROOT))) {
                errors.add(ExcelParserServiceImpl.DUPLICATE_SUPPLIER_CODE);
            }

            Map<String, Object> raw = new LinkedHashMap<>();
            raw.put("sourceItem", Integer.valueOf(matcher.group(1)));
            raw.put("supplierCode", supplierCode);
            raw.put("description", description);
            raw.put("brand", brand);
            raw.put("quantity", Integer.valueOf(matcher.group(5)));
            raw.put("costUsd", cost.toPlainString());
            raw.put("lineTotalUsd", lineTotal.toPlainString());
            raw.put("sourceLine", line.strip());

            rows.add(new ParsedRow(
                    rowNumber,
                    supplierCode,
                    description,
                    brand,
                    null,
                    null,
                    cost,
                    1,
                    raw,
                    errors));
        }
        return rows;
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value.replace(",", "")).setScale(4, RoundingMode.HALF_UP);
    }
}
