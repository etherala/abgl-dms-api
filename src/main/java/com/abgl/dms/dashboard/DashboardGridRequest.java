package com.abgl.dms.dashboard;

public record DashboardGridRequest(
        int startRow,
        int endRow,
        String search,
        String sortBy,
        String sortDirection) {

    public DashboardGridRequest {
        search = search == null ? "" : search.trim();
        sortDirection = sortDirection == null ? "asc" : sortDirection.trim();
    }

    public int pageSize() {
        return endRow - startRow;
    }
}
