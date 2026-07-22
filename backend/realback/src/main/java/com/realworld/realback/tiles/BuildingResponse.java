package com.realworld.realback.tiles;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record BuildingResponse(
        long id,
        UUID uuid,
        long tileId,
        UUID tileUuid,
        String modelKey,
        Integer houseNumber,
        String name,
        Integer ownerUserId,
        int occupancyType,
        BigDecimal positionX,
        BigDecimal positionZ,
        int rotationDegrees,
        JsonNode variant,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
