package com.abgl.dms.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Repository
public class AppUserRepository {

    private static final String FIND_FOR_AUTHENTICATION = """
            SELECT au.username, au.password_hash, au.enabled, au.locked_until,
                   COALESCE(
                       ARRAY_AGG(DISTINCT r.role_code) FILTER (WHERE r.role_code IS NOT NULL),
                       ARRAY[]::varchar[]
                   ) AS role_codes
            FROM dms.app_user au
            JOIN dms.user_master um
              ON LOWER(um.user_id) = LOWER(au.username)
             AND um.status = 'A'
             AND um.is_active = TRUE
            LEFT JOIN dms.app_user_role_mst urm
              ON urm.user_id = um.user_id
             AND urm.is_active = TRUE
            LEFT JOIN dms."role" r
              ON r.role_id = urm.role_id
             AND r.is_active = TRUE
            WHERE LOWER(au.username) = LOWER(?)
            GROUP BY au.username, au.password_hash, au.enabled, au.locked_until
            """;

    private static final String FIND_PROFILE_BY_USERNAME = """
            SELECT display_name
            FROM dms.app_user
            WHERE LOWER(username) = LOWER(?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public AppUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserDetails findForAuthentication(String username) {
        List<UserDetails> users = jdbcTemplate.query(FIND_FOR_AUTHENTICATION, (resultSet, rowNumber) -> {
            Timestamp lockedUntilTimestamp = resultSet.getTimestamp("locked_until");
            Instant lockedUntil = lockedUntilTimestamp == null ? null : lockedUntilTimestamp.toInstant();
            java.sql.Array roleCodesArray = resultSet.getArray("role_codes");
            String[] roleCodes;
            if (roleCodesArray == null) {
                roleCodes = new String[0];
            } else {
                try {
                    roleCodes = (String[]) roleCodesArray.getArray();
                } finally {
                    roleCodesArray.free();
                }
            }
            List<String> authorities = new ArrayList<>();
            authorities.add("ROLE_USER");
            authorities.addAll(Arrays.stream(roleCodes)
                    .map(roleCode -> roleCode.startsWith("ROLE_") ? roleCode : "ROLE_" + roleCode)
                    .toList());
            return User.withUsername(resultSet.getString("username"))
                    .password(resultSet.getString("password_hash"))
                    .authorities(authorities.stream().distinct().toArray(String[]::new))
                    .disabled(!resultSet.getBoolean("enabled"))
                    .accountLocked(lockedUntil != null && lockedUntil.isAfter(Instant.now()))
                    .build();
        }, username);

        if (users.isEmpty()) {
            throw new UsernameNotFoundException("User not found");
        }
        return users.getFirst();
    }

    public Optional<String> findDisplayNameByUsername(String username) {
        List<String> displayNames = jdbcTemplate.query(
                FIND_PROFILE_BY_USERNAME,
                (resultSet, rowNumber) -> resultSet.getString("display_name"),
                username);
        return displayNames.stream().findFirst();
    }
}
