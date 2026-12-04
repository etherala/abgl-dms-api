package com.abgl.dms.usermaintenance;

import java.util.List;

public record UserMaintenancePage(List<UserMaintenanceSummary> items, int page, int size, long totalElements) {

    public UserMaintenancePage {
        items = List.copyOf(items);
    }
}
