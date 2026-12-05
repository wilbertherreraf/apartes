package com.importadora.repuestos.util;

import java.util.List;

/**
 * Exportador CSV sin dependencias: UTF-8 con BOM, separador `;` y salto CRLF
 * (spec 8.9). Las celdas con separador, comillas o saltos se citan y las
 * comillas internas se duplican.
 */
public final class Csv {

    private static final String BOM = "\uFEFF";
    private static final String SEPARATOR = ";";
    private static final String LINE_END = "\r\n";

    private Csv() {
    }

    public static String render(List<String> header, List<List<String>> rows) {
        StringBuilder out = new StringBuilder(BOM);
        appendRow(out, header);
        for (List<String> row : rows) {
            appendRow(out, row);
        }
        return out.toString();
    }

    private static void appendRow(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(SEPARATOR);
            }
            out.append(cell(cells.get(i)));
        }
        out.append(LINE_END);
    }

    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(';') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
