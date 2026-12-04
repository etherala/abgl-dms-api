package com.abgl.dms.repository;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.sql.Array;
import java.sql.ResultSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppUserRepositoryTest {

    @Test
    void authenticationRequiresAnActiveApprovedMasterUser() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AppUserRepository repository = new AppUserRepository(jdbcTemplate);

        assertThrows(UsernameNotFoundException.class, () -> repository.findForAuthentication("alice"));

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                ArgumentMatchers.<RowMapper<UserDetails>>any(),
                ArgumentMatchers.eq("alice"));
        assertTrue(sqlCaptor.getValue().contains("um.status = 'A'"));
        assertTrue(sqlCaptor.getValue().contains("um.is_active = TRUE"));
        assertTrue(sqlCaptor.getValue().contains("app_user_role_mst"));
        assertTrue(sqlCaptor.getValue().contains("r.is_active = TRUE"));
    }

    @Test
    void authenticationAddsActiveRoleAuthorities() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ResultSet resultSet = mock(ResultSet.class);
        Array roleCodes = mock(Array.class);
        when(resultSet.getTimestamp("locked_until")).thenReturn(null);
        when(resultSet.getArray("role_codes")).thenReturn(roleCodes);
        when(roleCodes.getArray()).thenReturn(new String[]{"ADMIN"});
        when(resultSet.getString("username")).thenReturn("alice");
        when(resultSet.getString("password_hash")).thenReturn("encoded");
        when(resultSet.getBoolean("enabled")).thenReturn(true);
        when(jdbcTemplate.query(
                any(String.class), ArgumentMatchers.<RowMapper<UserDetails>>any(), eq("alice")))
                .thenAnswer(invocation -> {
                    RowMapper<UserDetails> mapper = invocation.getArgument(1);
                    return List.of(mapper.mapRow(resultSet, 0));
                });
        AppUserRepository repository = new AppUserRepository(jdbcTemplate);

        UserDetails user = repository.findForAuthentication("alice");

        assertEquals(Set.of("ROLE_USER", "ROLE_ADMIN"), user.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(java.util.stream.Collectors.toSet()));
        verify(roleCodes).free();
    }
}
