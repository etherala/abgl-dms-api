package com.abgl.dms.controller;

import com.abgl.dms.dashboard.DashboardService;
import com.abgl.dms.dashboard.DashboardGridPage;
import com.abgl.dms.dashboard.DashboardGridRequest;
import com.abgl.dms.dashboard.VaultDashboardGrid;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class DashboardControllerTest {

    @Test
    void returnsMenuPermissionsForAuthenticatedUser() {
        DashboardService service = mock(DashboardService.class);
        when(service.getMenuPermissions("alice")).thenReturn(List.of());
        DashboardController controller = new DashboardController(service);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertEquals(List.of(),
                controller.getMenuPermissions(authentication).getBody().get("items"));
        verify(service).getMenuPermissions("alice");
    }

    @Test
    void bankInterfaceStatusRequiresAdministrator() {
        DashboardController controller = new DashboardController(mock(DashboardService.class));
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.getBankInterfaceStatus(authentication));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    void bankInterfaceStatusReturnsItemsForAdmin() {
        DashboardService service = mock(DashboardService.class);
        when(service.getBankInterfaceStatus()).thenReturn(List.of());
        DashboardController controller = new DashboardController(service);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertEquals(List.of(),
                controller.getBankInterfaceStatus(authentication).getBody().get("items"));
        verify(service).getBankInterfaceStatus();
    }

    @Test
    void vaultGridUsesAuthenticatedUsernameAndRequestedBranch() {
        DashboardService service = mock(DashboardService.class);
        DashboardGridPage page = new DashboardGridPage(List.of(), 0, 0, 25);
        when(service.getVaultGridPage("alice", "BR-01", VaultDashboardGrid.PENDING_REGISTRATION,
                new DashboardGridRequest(0, 25, "", null, "asc"))).thenReturn(page);
        DashboardController controller = new DashboardController(service);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertEquals(page, controller.getVaultPendingRegistration(
                authentication, "BR-01", 0, 25, "", null, "asc").getBody());
        verify(service).getVaultGridPage("alice", "BR-01", VaultDashboardGrid.PENDING_REGISTRATION,
                new DashboardGridRequest(0, 25, "", null, "asc"));
    }

    @Test
    void vaultPhysicalTypeChartUsesAuthenticatedUsernameAndRequestedBranch() {
        DashboardService service = mock(DashboardService.class);
        List<Map<String, Object>> items = List.of(Map.of(
                "physical_type", "ORIGINAL",
                "pt_description", "Original",
                "document_count", 12));
        when(service.getVaultPhysicalTypes("alice", "BR-01")).thenReturn(items);
        DashboardController controller = new DashboardController(service);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertEquals(items,
                controller.getVaultPhysicalTypes(authentication, "BR-01").getBody().get("items"));
        verify(service).getVaultPhysicalTypes("alice", "BR-01");
    }
}
