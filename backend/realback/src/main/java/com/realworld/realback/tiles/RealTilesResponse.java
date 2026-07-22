package com.realworld.realback.tiles;

import java.util.List;

public record RealTilesResponse(
        int tileSize,
        Coordinate currentTile,
        List<TileResponse> tiles,
        List<TileLayoutResponse> layouts,
        List<BuildingResponse> buildings,
        List<BuildingUnitResponse> buildingUnits
) {
}
