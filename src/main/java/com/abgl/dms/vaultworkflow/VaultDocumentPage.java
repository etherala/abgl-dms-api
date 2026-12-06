package com.abgl.dms.vaultworkflow;

import java.util.List;

public record VaultDocumentPage(List<VaultDocumentRecord> items, long total, int page, int size) {}
