package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.ImportDocumentSummary;
import com.importadora.repuestos.dto.ImportPreview;
import com.importadora.repuestos.dto.ImportProfileSummary;
import com.importadora.repuestos.dto.PublishSummary;
import com.importadora.repuestos.dto.StagingRowView;
import com.importadora.repuestos.entity.ExternalSupplierEntity;
import com.importadora.repuestos.entity.ImportDocumentEntity;
import com.importadora.repuestos.entity.ImportProfileEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.PriceHistoryEntity;
import com.importadora.repuestos.entity.StagingProductEntity;
import com.importadora.repuestos.entity.SupplierReferenceEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.ExternalSupplierRepository;
import com.importadora.repuestos.repository.ImportDocumentRepository;
import com.importadora.repuestos.repository.ImportProfileRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.PriceHistoryRepository;
import com.importadora.repuestos.repository.StagingProductRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.service.ExcelParserService;
import com.importadora.repuestos.service.ImportCreateCommand;
import com.importadora.repuestos.service.ImportService;
import com.importadora.repuestos.service.ParsedRow;
import com.importadora.repuestos.service.PdfDigitalParserService;
import com.importadora.repuestos.service.PriceCalculator;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ImportServiceImpl implements ImportService {

    private final ImportDocumentRepository documents;
    private final ImportProfileRepository profiles;
    private final StagingProductRepository staging;
    private final MasterProductRepository products;
    private final SupplierReferenceRepository references;
    private final PriceHistoryRepository priceHistory;
    private final ExternalSupplierRepository suppliers;
    private final PdfDigitalParserService pdfParser;    
    private final ExcelParserService parser;
    private final PriceCalculator priceCalculator;

    public ImportServiceImpl(
            ImportDocumentRepository documents,
            ImportProfileRepository profiles,
            StagingProductRepository staging,
            MasterProductRepository products,
            SupplierReferenceRepository references,
            PriceHistoryRepository priceHistory,
            ExternalSupplierRepository suppliers,
            ExcelParserService parser,
            PdfDigitalParserService pdfParser,
            PriceCalculator priceCalculator) {
        this.documents = documents;
        this.profiles = profiles;
        this.staging = staging;
        this.products = products;
        this.references = references;
        this.priceHistory = priceHistory;
        this.suppliers = suppliers;
        this.pdfParser = pdfParser;
        this.parser = parser;
        this.priceCalculator = priceCalculator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ImportProfileSummary> listProfiles() {
        return profiles.findAll().stream()
                .filter(ImportProfileEntity::isActive)
                .map(profile -> new ImportProfileSummary(
                        profile.getId(),
                        profile.getName(),
                        profile.getType(),
                        profile.getHeaderRow(),
                        profile.getPriceCurrency()))
                .toList();
    }

    @Override
    @Transactional
    public ImportPreview create(ImportCreateCommand command, Long userId) {
        ImportProfileEntity profile = profiles.findById(command.profileId())
                .orElseThrow(() -> new NotFoundException("Perfil de importación no encontrado"));
        if (!"EXCEL".equals(profile.getType())) {
            throw new BusinessRuleException("Por ahora solo se soporta Excel (.xlsx / .xls)");
        }
        if (command.content() == null || command.content().length == 0) {
            throw new BusinessRuleException("El archivo está vacío");
        }
        if (command.porcentajeAdicion() == null || command.porcentajeAdicion().signum() < 0) {
            throw new BusinessRuleException("El porcentaje de adición no puede ser negativo");
        }
        if (command.tasaCambioUsdBs() == null || command.tasaCambioUsdBs().signum() <= 0) {
            throw new BusinessRuleException("La tasa de cambio debe ser mayor a cero");
        }
        requireNonNegative(command.fleteTotal(), "flete_total");
        requireNonNegative(command.aduanaTotal(), "aduana_total");
        requireNonNegative(command.polizaTotal(), "poliza_total");

        Long supplierId = suppliers.findFirstByActiveTrueOrderByIdAsc()
                .map(ExternalSupplierEntity::getId)
                .orElseThrow(() -> new BusinessRuleException("No hay proveedor externo configurado"));

        List<ParsedRow> parsed = "PDF_DIGITAL".equals(profile.getType())
                ? pdfParser.parse(command.content())
                : parser.parse(command.content(), profile.getColumnMap(), profile.getHeaderRow());                
        // List<ParsedRow> parsed = parser.parse(
        //         command.content(), profile.getColumnMap(), profile.getHeaderRow());
        if (parsed.isEmpty()) {
            throw new BusinessRuleException("El Excel no tiene filas de datos");
        }

        ImportDocumentEntity document = documents.save(ImportDocumentEntity.staging(
                supplierId,
                profile.getId(),
                command.fileName(),
                command.porcentajeAdicion(),
                command.tasaCambioUsdBs(),
                zeroIfNull(command.fleteTotal()),
                zeroIfNull(command.aduanaTotal()),
                zeroIfNull(command.polizaTotal()),
                userId));

        staging.saveAll(parsed.stream()
                .map(row -> new StagingProductEntity(
                        document.getId(),
                        row.rowNumber(),
                        row.raw(),
                        row.supplierCode(),
                        row.description(),
                        row.brand(),
                        row.compatibleVehicle(),
                        row.referenceOem(),
                        row.costOriginal(),
                        row.piecesPerBundle(),
                        row.errorCodes()))
                .toList());

        return preview(document.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public ImportPreview preview(Long documentId) {
        ImportDocumentEntity document = documents.findById(documentId)
                .orElseThrow(() -> new NotFoundException("Documento de importación no encontrado"));
        String priceCurrency = profiles.findById(document.getProfileId())
                .map(ImportProfileEntity::getPriceCurrency)
                .orElse(PriceCalculator.USD);
        List<StagingRowView> rows = staging.findByDocumentIdOrderByRowNumberAsc(documentId).stream()
                .map(row -> new StagingRowView(
                        row.getRowNumber(),
                        row.getSupplierCode(),
                        row.getDescription(),
                        row.getBrand(),
                        row.getCompatibleVehicle(),
                        row.getReferenceOem(),
                        row.getCostOriginal(),
                        row.getPiecesPerBundle(),
                        row.getErrorCodes()))
                .toList();
        int rowsWithErrors = (int) rows.stream().filter(row -> !row.errorCodes().isEmpty()).count();
        return new ImportPreview(
                document.getId(),
                document.getFileName(),
                document.getStatus(),
                document.getPorcentajeAdicion(),
                document.getTasaCambioUsdBs(),
                priceCurrency,
                document.getFleteTotal(),
                document.getAduanaTotal(),
                document.getPolizaTotal(),
                document.getCreatedAt(),
                rows.size(),
                rowsWithErrors,
                rows);
    }

    @Override
    @Transactional
    public PublishSummary publish(Long documentId, Long userId) {
        ImportDocumentEntity document = documents.findById(documentId)
                .orElseThrow(() -> new NotFoundException("Documento de importación no encontrado"));
        if (!"STAGING".equals(document.getStatus())) {
            throw new BusinessRuleException("El documento ya fue publicado o rechazado");
        }
        ImportProfileEntity profile = profiles.findById(document.getProfileId())
                .orElseThrow(() -> new NotFoundException("Perfil de importación no encontrado"));

        int published = 0;
        int skipped = 0;
        int created = 0;
        int updated = 0;
        int pricesChanged = 0;

        for (StagingProductEntity row : staging.findByDocumentIdOrderByRowNumberAsc(documentId)) {
            if (!row.getErrorCodes().isEmpty()) {
                skipped++;
                continue;
            }

            Resolution resolution = resolveProduct(row);
            if (resolution.created()) {
                created++;
            } else {
                updated++;
            }

            BigDecimal price = priceCalculator.salePriceBs(
                    row.getCostOriginal(),
                    document.getTasaCambioUsdBs(),
                    document.getPorcentajeAdicion(),
                    profile.getPriceCurrency());

            Optional<SupplierReferenceEntity> current =
                    references.findByProductIdAndIsCurrentTrue(resolution.product().getId());
            if (current.isPresent()) {
                SupplierReferenceEntity previous = current.get();
                if (previous.getSalePriceBs().compareTo(price) != 0) {
                    priceHistory.save(new PriceHistoryEntity(
                            previous.getId(), previous.getSalePriceBs(), price, userId));
                    pricesChanged++;
                }
                previous.markNotCurrent();
                // saveAndFlush: Hibernate ejecuta INSERTs antes que UPDATEs en un mismo
                // flush; sin forzar el UPDATE, el nuevo is_current=true choca con el
                // indice parcial supplier_references_current_uk.
                references.saveAndFlush(previous);
            }

            int pieces = row.getPiecesPerBundle() == null ? 1 : row.getPiecesPerBundle();
            references.save(new SupplierReferenceEntity(
                    documentId,
                    resolution.product().getId(),
                    row.getSupplierCode(),
                    row.getCostOriginal(),
                    profile.getPriceCurrency(),
                    pieces,
                    price));
            published++;
        }

        document.markPublished();
        documents.save(document);

        return new PublishSummary(documentId, published, skipped, created, updated, pricesChanged);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ImportDocumentSummary> list() {
        return documents.findAllByOrderByCreatedAtDesc().stream()
                .map(document -> new ImportDocumentSummary(
                        document.getId(),
                        document.getFileName(),
                        document.getStatus(),
                        document.getCreatedAt(),
                        document.getPublishedAt()))
                .toList();
    }

    private record Resolution(MasterProductEntity product, boolean created) {
    }

    private Resolution resolveProduct(StagingProductEntity row) {
        String reference = row.getReferenceOem();
        String brand = row.getBrand();

        Optional<MasterProductEntity> existing =
                StringUtils.hasText(reference) && StringUtils.hasText(brand)
                        ? products.findByBrandIgnoreCaseAndReferenceOemIgnoreCase(brand, reference)
                        : Optional.empty();

        if (existing.isEmpty() && StringUtils.hasText(row.getSupplierCode())) {
            existing = products.findByInternalCode(row.getSupplierCode());
        }

        if (existing.isPresent()) {
            MasterProductEntity product = existing.get();
            product.refreshFrom(row.getDescription(), brand, row.getCompatibleVehicle(), reference);
            products.save(product);
            return new Resolution(product, false);
        }

        String internalCode = uniqueInternalCode(row.getSupplierCode(), row.getRowNumber());
        MasterProductEntity product = products.save(new MasterProductEntity(
                internalCode,
                row.getDescription(),
                brand,
                row.getCompatibleVehicle(),
                reference));
        return new Resolution(product, true);
    }

    private String uniqueInternalCode(String supplierCode, int rowNumber) {
        String base = StringUtils.hasText(supplierCode) ? supplierCode : "IMP-" + rowNumber;
        if (!products.existsByInternalCode(base)) {
            return base;
        }
        String prefixed = "IMP-" + base;
        if (!products.existsByInternalCode(prefixed)) {
            return prefixed;
        }
        String candidate = prefixed + "-" + rowNumber;
        int suffix = 2;
        while (products.existsByInternalCode(candidate)) {
            candidate = prefixed + "-" + rowNumber + "-" + suffix++;
        }
        return candidate;
    }

    private static void requireNonNegative(BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw new BusinessRuleException(field + " no puede ser negativo");
        }
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
