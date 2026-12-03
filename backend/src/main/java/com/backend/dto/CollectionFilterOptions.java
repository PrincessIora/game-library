package com.backend.dto;

import java.util.List;

public record CollectionFilterOptions(
        List<String> genres,
        List<String> platforms
) {}
