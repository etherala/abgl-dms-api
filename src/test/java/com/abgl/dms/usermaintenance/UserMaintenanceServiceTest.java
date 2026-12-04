package com.abgl.dms.usermaintenance;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.country.CountryService;
import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.UserMaintenanceRepository;
import com.abgl.dms.repository.UserRoleRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

class UserMaintenanceServiceTest {

    @Test
    void createDraftNormalizesFieldsAndValidatesLookups() {
        UserMaintenanceRepository repository = mock(UserMaintenanceRepository.class);
        UserRoleRepository roleRepository = mock(UserRoleRepository.class);
        CountryService countryService = mock(CountryService.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("DOC_COLLECTION"))
                .thenReturn(List.of(new MetadataDropListItem("COLL", "Collection")));
        when(metadataDropListService.getValues("REPORT_GROUPS"))
                .thenReturn(List.of(new MetadataDropListItem("REPORT", "Report group")));
        when(metadataDropListService.getValues("ADMIN_CENTERS"))
                .thenReturn(List.of(new MetadataDropListItem("CENTER", "Admin center")));
        UserMaintenanceService service = new UserMaintenanceService(
                repository, roleRepository, countryService, metadataDropListService, mock(AppAuditService.class));
        UserMaintenanceInput input = new UserMaintenanceInput(
                " user1 ", null, " Alice ", null, " User ", " alice@example.com ",
                null, null, null, null, null, List.of(1L), List.of("COLL"),
                List.of("REPORT"), List.of(new UserAdminCenterInput("CENTER", "P", true)));

        service.createDraft(input, "maker", "127.0.0.1");

        ArgumentCaptor<UserMaintenanceInput> captor = ArgumentCaptor.forClass(UserMaintenanceInput.class);
        verify(repository).createDraft(captor.capture(), eq("maker"), eq("127.0.0.1"));
        assertEquals("user1", captor.getValue().userId());
        assertEquals("Alice", captor.getValue().firstName());
        verify(roleRepository).validateActiveRoles(List.of(1L));
    }

    @Test
    void createDraftRejectsMultipleActivePrimaryCenters() {
        UserMaintenanceRepository repository = mock(UserMaintenanceRepository.class);
        UserRoleRepository roleRepository = mock(UserRoleRepository.class);
        CountryService countryService = mock(CountryService.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        when(metadataDropListService.getValues("ADMIN_CENTERS")).thenReturn(List.of(
                new MetadataDropListItem("CENTER-1", "One"),
                new MetadataDropListItem("CENTER-2", "Two")));
        when(metadataDropListService.getValues("DOC_COLLECTION")).thenReturn(List.of());
        when(metadataDropListService.getValues("REPORT_GROUPS")).thenReturn(List.of());
        UserMaintenanceService service = new UserMaintenanceService(
                repository, roleRepository, countryService, metadataDropListService, mock(AppAuditService.class));
        UserMaintenanceInput input = new UserMaintenanceInput(
                "user1", null, "Alice", null, "User", "alice@example.com",
                null, null, null, null, true, List.of(), List.of(), List.of(),
                List.of(new UserAdminCenterInput("CENTER-1", "P", true),
                        new UserAdminCenterInput("CENTER-2", "P", true)));

        assertThrows(IllegalArgumentException.class,
                () -> service.createDraft(input, "maker", "127.0.0.1"));
    }

    @Test
    void auditUsesSharedAppAuditServiceForUserAndWorkbenchCodes() {
        UserMaintenanceRepository repository = mock(UserMaintenanceRepository.class);
        UserRoleRepository roleRepository = mock(UserRoleRepository.class);
        CountryService countryService = mock(CountryService.class);
        MetadataDropListService metadataDropListService = mock(MetadataDropListService.class);
        AppAuditService appAuditService = mock(AppAuditService.class);
        List<AppAuditItem> audit = List.of(new AppAuditItem(
                259, "I", "USER_MAINTENANCE", "WB:admin7", "admin", null, "Created user draft", "Draft."));
        when(appAuditService.getAudit("USER_MAINTENANCE", List.of("admin7", "WB:admin7")))
                .thenReturn(audit);
        UserMaintenanceService service = new UserMaintenanceService(
                repository, roleRepository, countryService, metadataDropListService, appAuditService);

        assertEquals(audit, service.getAudit(" admin7 "));
        verify(appAuditService).getAudit("USER_MAINTENANCE", List.of("admin7", "WB:admin7"));
    }

}
