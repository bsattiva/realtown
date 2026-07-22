package com.realworld.realback.tiles;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TileLayoutResponse(
        long id,
        UUID uuid,
        int schemaVersion,
        String name,
        JsonNode layout,
        Integer authorId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
