package com.abgl.dms.repository;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import com.abgl.dms.usermaintenance.RoleLookupItem;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserRoleRepositoryTest {

    @Test
    void roleLookupOnlyReturnsActiveRolesWithDisplayFields() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UserRoleRepository repository = new UserRoleRepository(jdbcTemplate);

        repository.findActiveRoles();

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<RoleLookupItem>>any());
        assertTrue(sqlCaptor.getValue().contains("FROM dms.\"role\""));
        assertTrue(sqlCaptor.getValue().contains("WHERE is_active = TRUE"));
        assertTrue(sqlCaptor.getValue().contains("role_id, role_code, role_name"));
    }
}
