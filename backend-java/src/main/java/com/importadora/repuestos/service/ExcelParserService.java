package com.importadora.repuestos.service;

import java.util.List;
import java.util.Map;

public interface ExcelParserService {

    /**
     * @param headerRow fila Excel (1-based) donde esta la cabecera; los datos
     *                  empiezan en la fila siguiente.
     */
    List<ParsedRow> parse(byte[] content, Map<String, String> columnMap, int headerRow);
}
