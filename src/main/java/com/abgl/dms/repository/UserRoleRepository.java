package com.abgl.dms.repository;

import com.abgl.dms.usermaintenance.RoleLookupItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
public class UserRoleRepository {

    private final JdbcTemplate jdbcTemplate;

    public UserRoleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<RoleLookupItem> findActiveRoles() {
        return jdbcTemplate.query("""
                SELECT role_id, role_code, role_name
                  FROM dms."role"
                 WHERE is_active = TRUE
                 ORDER BY role_name, role_id
                """, (rs, rowNum) -> new RoleLookupItem(
                rs.getLong("role_id"), rs.getString("role_code"), rs.getString("role_name")));
    }

    public void validateActiveRoles(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return;
        }
        Set<Long> uniqueIds = Set.copyOf(roleIds);
        if (uniqueIds.size() != roleIds.size()) {
            throw new IllegalArgumentException("Role selections must not contain duplicates");
        }
        String placeholders = uniqueIds.stream().map(ignored -> "?").collect(Collectors.joining(","));
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dms.\"role\" WHERE is_active = TRUE AND role_id IN ("
                        + placeholders + ")",
                Integer.class, uniqueIds.toArray());
        if (count == null || count != uniqueIds.size()) {
            throw new IllegalArgumentException("One or more selected roles are missing or inactive");
        }
    }
}
