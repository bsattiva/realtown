package com.realworld.realback.tiles;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TileResponse(
        long id,
        UUID uuid,
        Coordinate coord,
        long layoutId,
        UUID layoutUuid,
        int rotationDegrees,
        String name,
        Integer userId,
        String status,
        JsonNode variant,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
