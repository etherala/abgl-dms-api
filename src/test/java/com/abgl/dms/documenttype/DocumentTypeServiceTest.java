package com.abgl.dms.documenttype;

import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.DocumentTypeMaintenanceRepository;
import com.abgl.dms.repository.DocumentTypeRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentTypeServiceTest {

    @Test
    void normalizesCreateInputAndValidatesCategoryFromMetadata() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_CATEGORY"))
                .thenReturn(List.of(new MetadataDropListItem("LEGAL", "Legal documents")));
        when(metadataDropListService.getValues("DOC_COLLECTION"))
                .thenReturn(List.of(new MetadataDropListItem("AUDIT", "Audit")));
        DocumentTypeService service = service(maintenanceRepository, metadataDropListService);

        service.createDraft(input(" legal ", " YEARS "), "maker", "127.0.0.1");

        ArgumentCaptor<DocumentTypeMaintenanceInput> captor =
                ArgumentCaptor.forClass(DocumentTypeMaintenanceInput.class);
        verify(maintenanceRepository).createDraft(captor.capture(), eq("maker"), eq("127.0.0.1"));
        assertEquals("LEGAL", captor.getValue().documentCategory());
        assertEquals("Y", captor.getValue().retentionPeriodUnit());
        assertEquals("MAKER_CHECKER", captor.getValue().approvalType());
        assertEquals(false, captor.getValue().criticalIndicator());
        assertEquals(true, captor.getValue().isActive());
        assertEquals(List.of("AUDIT"), captor.getValue().collectionIds());
    }

    @Test
    void rejectsUnsupportedCategoryBeforeSaving() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_CATEGORY")).thenReturn(List.of());
        DocumentTypeService service = service(maintenanceRepository, metadataDropListService);

        assertThrows(IllegalArgumentException.class,
                () -> service.createDraft(input("UNKNOWN", null), "maker", "127.0.0.1"));
        verifyNoInteractions(maintenanceRepository);
    }

    @Test
    void rejectsExpiryDateMandatoryWithoutTracking() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_CATEGORY"))
                .thenReturn(List.of(new MetadataDropListItem("LEGAL", "Legal documents")));
        when(metadataDropListService.getValues("DOC_COLLECTION")).thenReturn(List.of());
        DocumentTypeService service = service(maintenanceRepository, metadataDropListService);
        DocumentTypeMaintenanceInput input = new DocumentTypeMaintenanceInput(
                "LEGAL_DOC", "LEGAL", "Legal document", null,
                null, null, null, null, "AUTO", false, true,
                null, null, null, null, null, List.of());

        assertThrows(IllegalArgumentException.class,
                () -> service.createDraft(input, "maker", "127.0.0.1"));
        verifyNoInteractions(maintenanceRepository);
    }

    @Test
    void normalizesAndDeduplicatesCollectionCodesAgainstActiveMetadata() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_CATEGORY"))
                .thenReturn(List.of(new MetadataDropListItem("LEGAL", "Legal documents")));
        when(metadataDropListService.getValues("DOC_COLLECTION"))
                .thenReturn(List.of(
                        new MetadataDropListItem("AUDIT", "Audit"),
                        new MetadataDropListItem("LOAN", "Loan")));
        DocumentTypeService service = service(maintenanceRepository, metadataDropListService);

        service.createDraft(input("LEGAL", null, List.of(" audit ", "AUDIT", "loan")), "maker", "127.0.0.1");

        ArgumentCaptor<DocumentTypeMaintenanceInput> captor =
                ArgumentCaptor.forClass(DocumentTypeMaintenanceInput.class);
        verify(maintenanceRepository).createDraft(captor.capture(), eq("maker"), eq("127.0.0.1"));
        assertEquals(List.of("AUDIT", "LOAN"), captor.getValue().collectionIds());
    }

    @Test
    void rejectsUnknownCollectionBeforeSaving() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_CATEGORY"))
                .thenReturn(List.of(new MetadataDropListItem("LEGAL", "Legal documents")));
        when(metadataDropListService.getValues("DOC_COLLECTION")).thenReturn(List.of());
        DocumentTypeService service = service(maintenanceRepository, metadataDropListService);

        assertThrows(IllegalArgumentException.class,
                () -> service.createDraft(input("LEGAL", null, List.of("UNKNOWN")), "maker", "127.0.0.1"));
        verifyNoInteractions(maintenanceRepository);
    }

    @Test
    void auditReadsMainAndWorkbenchEventsThroughCommonService() {
        DocumentTypeMaintenanceRepository maintenanceRepository =
                mock(DocumentTypeMaintenanceRepository.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        DocumentTypeService service = new DocumentTypeService(
                mock(DocumentTypeRepository.class), maintenanceRepository,
                mock(MetadataDropListService.class), appAuditService);

        service.getAudit(1002);

        verify(appAuditService).getAudit(
                "DOCUMENT_TYPE_MAINTENANCE", List.of("1002", "WB:1002"));
    }

    private static DocumentTypeService service(
            DocumentTypeMaintenanceRepository repository,
            MetadataDropListService metadataDropListService) {
        return new DocumentTypeService(
                mock(DocumentTypeRepository.class), repository,
                metadataDropListService, mock(AppAuditService.class));
    }

    private static DocumentTypeMaintenanceInput input(String category, String unit) {
        return input(category, unit, List.of("AUDIT"));
    }

    private static DocumentTypeMaintenanceInput input(
            String category, String unit, List<String> collectionIds) {
        return new DocumentTypeMaintenanceInput(
                " LEGAL_DOC ", category, " Legal document ", " Document description ",
                5, unit, null, null, "maker_checker", null, null,
                null, null, null, null, null, collectionIds);
    }
}
