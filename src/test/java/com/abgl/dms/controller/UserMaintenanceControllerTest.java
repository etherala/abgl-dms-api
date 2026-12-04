package com.abgl.dms.controller;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.usermaintenance.RoleLookupItem;
import com.abgl.dms.usermaintenance.UserMaintenancePage;
import com.abgl.dms.usermaintenance.UserMaintenanceInput;
import com.abgl.dms.usermaintenance.UserMaintenanceSearch;
import com.abgl.dms.usermaintenance.UserMaintenanceService;
import com.abgl.dms.usermaintenance.UserMaintenanceSummary;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserMaintenanceControllerTest {

    @Test
    void roleLookupUsesRoleIdAndNameValuesInItemsEnvelope() throws Exception {
        UserMaintenanceService service = mock(UserMaintenanceService.class);
        when(service.getRoles()).thenReturn(List.of(new RoleLookupItem(7L, "ADMIN", "Administrator")));
        UserMaintenanceController controller = new UserMaintenanceController(service);

        String response = new ObjectMapper().writeValueAsString(controller.getRoles());

        assertEquals(
                "{\"items\":[{\"role_id\":7,\"role_code\":\"ADMIN\",\"role_name\":\"Administrator\"}]}",
                response);
    }

    @Test
    void lookupPathsRemainSeparateFromTheExistingUserLookup() {
        UserMaintenanceService service = mock(UserMaintenanceService.class);
        UserMaintenanceController controller = new UserMaintenanceController(service);

        assertEquals("/api/users/maintenance", UserMaintenanceController.class
                .getAnnotation(org.springframework.web.bind.annotation.RequestMapping.class)
                .value()[0]);
        assertEquals(Map.of("items", List.of()), controller.getPending());
    }

    @Test
    void searchResponseUsesSnakeCaseUserFields() throws Exception {
        UserMaintenanceService service = mock(UserMaintenanceService.class);
        when(service.search(org.mockito.ArgumentMatchers.any(UserMaintenanceSearch.class)))
                .thenReturn(new UserMaintenancePage(List.of(new UserMaintenanceSummary(
                        "user-1", null, "First", "Last", "user@example.com", "IT", "IN", "I",
                        true, 1, "INSERT", null)),
                        0, 25, 1));
        UserMaintenanceController controller = new UserMaintenanceController(service);

        String response = new ObjectMapper().writeValueAsString(
                controller.search(new UserMaintenanceSearch(
                        null, null, null, null, null, null, null, null, null)));

        org.junit.jupiter.api.Assertions.assertTrue(response.contains("\"user_id\":\"user-1\""));
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("\"first_name\":\"First\""));
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("\"department\":\"IT\""));
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("\"country_code\":\"IN\""));
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("\"action_type\":\"INSERT\""));
    }

    @Test
    void userAuditReturnsBareCamelCaseArray() throws Exception {
        UserMaintenanceService service = mock(UserMaintenanceService.class);
        when(service.getAudit("admin7")).thenReturn(List.of(new AppAuditItem(
                259, "I", "USER_MAINTENANCE", "WB:admin7", "admin", null,
                "Created user draft", "User record created as a draft.")));
        UserMaintenanceController controller = new UserMaintenanceController(service);

        String response = new ObjectMapper().writeValueAsString(controller.getAudit("admin7"));

        assertEquals("""
                [{"auditId":259,"actionType":"I","workflowType":"USER_MAINTENANCE","workflowCode":"WB:admin7","actionBy":"admin","actionAt":null,"actionDescription":"Created user draft","remarks":"User record created as a draft."}]
                """.trim(), response);
    }

    @Test
    void requestDeserializesSnakeCaseFieldsAndFalseIsActive() throws Exception {
        UserMaintenanceInput input = new ObjectMapper().readValue("""
                {
                  "user_id": "user-1",
                  "first_name": "First",
                  "last_name": "Last",
                  "email": "user@example.com",
                  "country_code": "IN",
                  "is_active": false,
                  "role_ids": [7],
                  "collection_ids": ["COLL"],
                  "report_group_ids": ["REPORT"],
                  "admin_centers": [
                    {"admin_center_id": "CENTER", "admin_center_type": "P", "is_active": true}
                  ]
                }
                """, UserMaintenanceInput.class);

        assertEquals("user-1", input.userId());
        assertEquals("IN", input.country());
        assertEquals(false, input.isActive());
        assertEquals(List.of(7L), input.roleIds());
        assertEquals("CENTER", input.adminCenters().getFirst().adminCenterId());
    }
}
