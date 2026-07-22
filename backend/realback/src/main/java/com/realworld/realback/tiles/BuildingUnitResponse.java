package com.realworld.realback.tiles;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record BuildingUnitResponse(
        long id,
        UUID uuid,
        long buildingId,
        UUID buildingUuid,
        Integer unitNumber,
        String name,
        Integer ownerUserId,
        int occupancyType,
        JsonNode variant,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
