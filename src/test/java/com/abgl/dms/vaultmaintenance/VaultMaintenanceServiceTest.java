package com.abgl.dms.vaultmaintenance;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.repository.VaultMaintenanceRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VaultMaintenanceServiceTest {

    @Test
    void rejectsUnsupportedSearchStatusBeforeQueryingRepository() {
        VaultMaintenanceRepository repository = mock(VaultMaintenanceRepository.class);
        VaultMaintenanceService service = service(repository);
        VaultMaintenanceSearch search = new VaultMaintenanceSearch(
                null, null, null, null, null, null, null, "X", null, null, 0, 25);

        assertThrows(IllegalArgumentException.class, () -> service.search(search));
        verifyNoInteractions(repository);
    }

    @Test
    void normalizesOptionalHierarchyCodesBeforeQueryingRepository() {
        VaultMaintenanceRepository repository = mock(VaultMaintenanceRepository.class);
        VaultMaintenanceService service = service(repository);
        VaultHierarchy expected = new VaultHierarchy(
                List.of(new VaultHierarchyOption("LOC-01", "Central")),
                List.of(), List.of(), List.of(), List.of());
        when(repository.findHierarchy("LOC-01", null, null, null)).thenReturn(expected);

        assertEquals(expected, service.getHierarchy(" LOC-01 ", " ", null, null));
        verify(repository).findHierarchy("LOC-01", null, null, null);
    }

    @Test
    void rejectsMissingOrUnsupportedHierarchyChildQueries() {
        VaultMaintenanceRepository repository = mock(VaultMaintenanceRepository.class);
        VaultMaintenanceService service = service(repository);

        assertThrows(IllegalArgumentException.class,
                () -> service.getHierarchyChildren("VAULT_LOCATION", " ", "VAULT_BRANCH"));
        assertThrows(IllegalArgumentException.class,
                () -> service.getHierarchyChildren("VAULT_LOCATION", "LOC-01", "VAULT_ROOM"));
        verifyNoInteractions(repository);
    }

    @Test
    void acceptsEstablishedMixedCaseShelfTypeForRackChildren() {
        VaultMaintenanceRepository repository = mock(VaultMaintenanceRepository.class);
        VaultMaintenanceService service = service(repository);
        VaultHierarchyOption shelf = new VaultHierarchyOption("SHELF-01", "Shelf A");
        when(repository.findHierarchyChildren("VAULT_RACK", "RACK-01", "VAULT_SHELF"))
                .thenReturn(List.of(shelf));

        assertEquals(List.of(shelf), service.getHierarchyChildren("VAULT_RACK", " RACK-01 ", "VAULT_SHELF"));
        verify(repository).findHierarchyChildren("VAULT_RACK", "RACK-01", "VAULT_SHELF");
    }

    @Test
    void recordAndWorkbenchAuditsUseSharedAppAuditService() {
        VaultMaintenanceRepository repository = mock(VaultMaintenanceRepository.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        VaultMaintenanceService service = new VaultMaintenanceService(repository, appAuditService);
        AppAuditItem recordAudit = new AppAuditItem(
                1, "A", "VAULT_STORAGE", "51", "checker", null, "Approved vault record", "Approved.");
        AppAuditItem workbenchAudit = new AppAuditItem(
                2, "I", "VAULT_STORAGE", "WB:8ca2cc9c-9a7f-4de5-9a31-06e66d6e47d2",
                "maker", null, "Saved vault draft", "Draft.");
        when(appAuditService.getVaultRecordAudit("VAULT_STORAGE", "51")).thenReturn(List.of(recordAudit));
        when(appAuditService.getVaultWorkbenchAudit(
                "VAULT_STORAGE", workbenchAudit.workflowCode())).thenReturn(List.of(workbenchAudit));

        assertEquals(List.of(recordAudit), service.getAudit(51));
        assertEquals(List.of(workbenchAudit), service.getWorkbenchAudit(
                java.util.UUID.fromString("8ca2cc9c-9a7f-4de5-9a31-06e66d6e47d2")));
        verify(repository).validateAuditRecord(51);
    }

    private static VaultMaintenanceService service(VaultMaintenanceRepository repository) {
        return new VaultMaintenanceService(repository, mock(AppAuditService.class));
    }
}
