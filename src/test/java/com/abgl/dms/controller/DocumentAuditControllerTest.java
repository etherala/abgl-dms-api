package com.abgl.dms.controller;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.documentaudit.DocumentAuditRequest;
import com.abgl.dms.documentaudit.DocumentAuditService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentAuditControllerTest {

    @Test
    void documentAuditReturnsBareCamelCaseArray() throws Exception {
        DocumentAuditService service = mock(DocumentAuditService.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("admin");
        when(service.getAudit(390, "DOC_UPLOAD", "admin")).thenReturn(List.of(new AppAuditItem(
                246, "I", "DOC_UPLOAD", "390", "admin", null,
                "Saved document draft", "Document saved as Draft.")));
        DocumentAuditController controller = new DocumentAuditController(service);

        String response = new ObjectMapper().writeValueAsString(controller.getAudit(
                authentication, new DocumentAuditRequest(390L, "DOC_UPLOAD")));

        assertEquals("""
                [{"auditId":246,"actionType":"I","workflowType":"DOC_UPLOAD","workflowCode":"390","actionBy":"admin","actionAt":null,"actionDescription":"Saved document draft","remarks":"Document saved as Draft."}]
                """.trim(), response);
    }
}
