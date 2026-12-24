package com.sanvimasale.store.catalog.dto;

import java.util.List;
import java.util.UUID;

public record CategoryTreeNode(
        UUID id,
        UUID parentId,
        String name,
        String slug,
        String description,
        int sortOrder,
        List<CategoryTreeNode> children
) {}
