package com.abgl.dms.metadata;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.cache.AppCacheInitializer;
import com.abgl.dms.repository.MetadataMaintenanceRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

class MetadataMaintenanceServiceTest {

    @Test
    void rejectsParentTypeAndCodeMismatchBeforeRepositoryCall() {
        MetadataMaintenanceRepository repository = mock(MetadataMaintenanceRepository.class);
        MetadataMaintenanceService service = new MetadataMaintenanceService(
                repository, mock(AppCacheInitializer.class), mock(AppAuditService.class));
        MetadataMaintenanceInput input = new MetadataMaintenanceInput(
                "VAULT_BRANCH", "BRANCH-01", "Branch 01",
                "REGION", null, true);

        assertThrows(IllegalArgumentException.class,
                () -> service.createDraft(input, "admin", "127.0.0.1"));
        verifyNoInteractions(repository);
    }

    @Test
    void acceptsNullParentPair() {
        MetadataMaintenanceRepository repository = mock(MetadataMaintenanceRepository.class);
        MetadataMaintenanceService service = new MetadataMaintenanceService(
                repository, mock(AppCacheInitializer.class), mock(AppAuditService.class));
        MetadataMaintenanceInput input = new MetadataMaintenanceInput(
                "VAULT_BRANCH", "BRANCH-01", "Branch 01",
                null, null, true);

        service.createDraft(input, "admin", "127.0.0.1");
    }

    @Test
    void recordAuditUsesSharedAppAuditService() {
        MetadataMaintenanceRepository repository = mock(MetadataMaintenanceRepository.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        List<AppAuditItem> expected = List.of(new AppAuditItem(
                1, "A", "METADATA_DROPLIST", "18", "checker", null, "Approved metadata record", "Approved."));
        when(appAuditService.getAudit("METADATA_DROPLIST", "18")).thenReturn(expected);
        MetadataMaintenanceService service = new MetadataMaintenanceService(
                repository, mock(AppCacheInitializer.class), appAuditService);

        assertEquals(expected, service.getAudit(18));
        verify(repository).findRecord(18);
        verify(appAuditService).getAudit("METADATA_DROPLIST", "18");
    }
}
