package com.abgl.dms.vaultworkflow;

public record VaultDocumentSearch(
        String keyword,
        String status,
        Integer page,
        Integer size
) {}
