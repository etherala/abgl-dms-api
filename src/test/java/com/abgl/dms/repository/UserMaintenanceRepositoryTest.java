package com.abgl.dms.repository;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class UserMaintenanceRepositoryTest {

    @Test
    void userIdAvailabilityChecksMasterAndWorkbench() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UserMaintenanceRepository repository = new UserMaintenanceRepository(jdbcTemplate);

        repository.isUserIdAvailable("user-1");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(sqlCaptor.capture(), eq(Boolean.class),
                eq("user-1"), eq("user-1"));
        assertTrue(sqlCaptor.getValue().contains("FROM dms.user_master"));
        assertTrue(sqlCaptor.getValue().contains("FROM dms.user_wb"));
    }

    @Test
    void promotionCopiesWorkbenchMappingPrimaryKeysIntoMaster() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UserMaintenanceRepository repository = new UserMaintenanceRepository(jdbcTemplate);

        repository.promoteMappings("user-1", "checker", 3);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, times(4)).update(
                sqlCaptor.capture(), eq(3), eq("checker"), eq("user-1"));
        assertMappingIdTransfer(sqlCaptor.getAllValues(), Map.of(
                "dms.app_user_role_mst", "user_role_id",
                "dms.app_user_doc_collection_mst", "user_collection_id",
                "dms.app_user_rpt_group_mst", "user_rpt_group_id",
                "dms.app_user_admin_center_mst", "user_admin_center_id"),
                "wb", "mst");
    }

    @Test
    void archivalCopiesMasterMappingPrimaryKeysIntoAudit() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UserMaintenanceRepository repository = new UserMaintenanceRepository(jdbcTemplate);

        repository.archiveMappings("user-1");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, times(4)).update(sqlCaptor.capture(), eq("user-1"));
        assertMappingIdTransfer(sqlCaptor.getAllValues(), Map.of(
                "dms.app_user_role_au", "user_role_id",
                "dms.app_user_doc_collection_au", "user_collection_id",
                "dms.app_user_rpt_group_au", "user_rpt_group_id",
                "dms.app_user_admin_center_au", "user_admin_center_id"),
                "mst", "au");
    }

    @Test
    void approvalKeepsMappingTransferTransactional() throws Exception {
        assertNotNull(UserMaintenanceRepository.class
                .getMethod("approve", String.class, String.class, String.class)
                .getAnnotation(Transactional.class));
    }

    private static void assertMappingIdTransfer(
            List<String> sqlStatements,
            Map<String, String> idByTarget,
            String sourceSuffix,
            String targetSuffix) {
        for (Map.Entry<String, String> entry : idByTarget.entrySet()) {
            String table = entry.getKey();
            String id = entry.getValue();
            String sql = sqlStatements.stream()
                    .filter(statement -> statement.contains("INSERT INTO " + table))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Missing mapping insert for " + table));
            assertTrue(sql.contains("(" + id + ", user_id,"));
            assertTrue(sql.contains("SELECT " + id + ", user_id,"));
            assertTrue(sql.contains("FROM " + table.substring(0, table.lastIndexOf('_'))
                    + "_" + sourceSuffix));
            assertTrue(table.endsWith("_" + targetSuffix));
        }
    }
}
