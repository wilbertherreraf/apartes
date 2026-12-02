package com.importadora.repuestos.service;

import java.util.List;

public interface PdfDigitalParserService {

    List<ParsedRow> parse(byte[] content);
}
