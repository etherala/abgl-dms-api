package com.abgl.dms.documentaudit;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.documentupload.DocumentNotAccessibleException;
import com.abgl.dms.repository.DocumentAuditRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentAuditServiceTest {

    @Test
    void fetchesAuditThroughSharedServiceAfterVisibilityCheck() {
        DocumentAuditRepository documentRepository = mock(DocumentAuditRepository.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        AppAuditItem item = new AppAuditItem(
                246, "I", "DOC_UPLOAD", "390", "admin", null, "Saved document draft", "Draft.");
        when(documentRepository.isVisibleToUser(390, "admin")).thenReturn(true);
        when(appAuditService.getAudit("DOC_UPLOAD", "390")).thenReturn(List.of(item));
        DocumentAuditService service = new DocumentAuditService(documentRepository, appAuditService);

        assertEquals(List.of(item), service.getAudit(390, "DOC_UPLOAD", "admin"));
        verify(appAuditService).getAudit("DOC_UPLOAD", "390");
    }

    @Test
    void doesNotFetchAuditWhenDocumentIsNotVisible() {
        DocumentAuditRepository documentRepository = mock(DocumentAuditRepository.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        when(documentRepository.isVisibleToUser(390, "admin")).thenReturn(false);
        DocumentAuditService service = new DocumentAuditService(documentRepository, appAuditService);

        assertThrows(DocumentNotAccessibleException.class,
                () -> service.getAudit(390, "DOC_UPLOAD", "admin"));
        verifyNoInteractions(appAuditService);
    }
}
