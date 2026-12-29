package com.abgl.dms.dashboard;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardServiceTest {

    @Test
    void rejectsUnassignedAdminCenter() {
        DashboardRepository repository = mock(DashboardRepository.class);
        when(repository.isAdminCenterAssigned("alice", "HQ")).thenReturn(false);
        DashboardService service = new DashboardService(repository);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getKpis("alice", "HQ"));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    void allCentersDoesNotRequireAnAssignmentCheck() {
        DashboardRepository repository = mock(DashboardRepository.class);
        when(repository.findKpis("alice", "ALL")).thenReturn(Map.of("total_documents", 12));
        DashboardService service = new DashboardService(repository);

        Map<String, Object> result = service.getKpis("alice", "ALL");

        assertEquals(12, result.get("total_documents"));
        verify(repository).findKpis("alice", "ALL");
    }

    @Test
    void vaultPhysicalTypesAreScopedToTheAuthenticatedUserAndBranch() {
        DashboardRepository repository = mock(DashboardRepository.class);
        List<Map<String, Object>> physicalTypes = List.of(Map.of(
                "physical_type", "ORIGINAL",
                "pt_description", "Original",
                "document_count", 12));
        when(repository.findVaultPhysicalTypes("alice", "BR-01")).thenReturn(physicalTypes);
        when(repository.isAdminCenterAssigned("alice", "BR-01")).thenReturn(true);
        DashboardService service = new DashboardService(repository);

        assertEquals(physicalTypes, service.getVaultPhysicalTypes("alice", "BR-01"));
        verify(repository).findVaultPhysicalTypes("alice", "BR-01");
    }

    @Test
    void returnsMenuPermissionsForAuthenticatedUser() {
        DashboardRepository repository = mock(DashboardRepository.class);
        List<Map<String, Object>> items = List.of(Map.of(
                "menu_code", "search",
                "menu_name", "Document Search"));
        when(repository.findMenuPermissions("alice")).thenReturn(items);
        DashboardService service = new DashboardService(repository);

        assertEquals(items, service.getMenuPermissions("alice"));
        verify(repository).findMenuPermissions("alice");
    }

    @Test
    void vaultDashboardGridEnforcesBranchAuthorization() {
        DashboardRepository repository = mock(DashboardRepository.class);
        when(repository.isAdminCenterAssigned("alice", "HQ")).thenReturn(false);
        DashboardService service = new DashboardService(repository);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getVaultGridPage("alice", "HQ", VaultDashboardGrid.AUTHORIZED_RECORDS,
                        new DashboardGridRequest(0, 25, "", null, "asc")));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
                .findVaultGridPage(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any());
    }
}
