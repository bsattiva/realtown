package com.realworld.realback.tiles;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RealTilesService {

    private final int tileSize;
    private final TileRepository tileRepository;

    public RealTilesService(
            @Value("${realworld.tile-size}") int tileSize,
            TileRepository tileRepository
    ) {
        this.tileSize = tileSize;
        this.tileRepository = tileRepository;
    }

    public RealTilesResponse getTilesAround(
            double worldX,
            double worldZ,
            Double headingDegrees,
            String direction,
            int lookahead
    ) {
        Coordinate currentTile = new Coordinate(toTileCoord(worldX), toTileCoord(worldZ));
        List<Coordinate> requestedCoords = requestedCoordinates(currentTile, headingDegrees, direction, lookahead);

        List<TileResponse> tiles = tileRepository.findTiles(requestedCoords);
        List<Long> tileIds = tiles.stream().map(TileResponse::id).toList();
        List<Long> layoutIds = tiles.stream().map(TileResponse::layoutId).distinct().toList();

        List<BuildingResponse> buildings = tileRepository.findBuildings(tileIds);
        List<Long> buildingIds = buildings.stream().map(BuildingResponse::id).toList();

        return new RealTilesResponse(
                tileSize,
                currentTile,
                tiles,
                tileRepository.findLayouts(layoutIds),
                buildings,
                tileRepository.findBuildingUnits(buildingIds)
        );
    }

    private int toTileCoord(double worldCoord) {
        return (int) Math.floor(worldCoord / tileSize);
    }

    private List<Coordinate> requestedCoordinates(
            Coordinate currentTile,
            Double headingDegrees,
            String direction,
            int lookahead
    ) {
        Set<Coordinate> coords = new LinkedHashSet<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                coords.add(new Coordinate(currentTile.x() + dx, currentTile.z() + dz));
            }
        }

        Coordinate heading = headingVector(headingDegrees, direction);
        for (int step = 1; step <= lookahead; step++) {
            int centerX = currentTile.x() + heading.x() * (step + 1);
            int centerZ = currentTile.z() + heading.z() * (step + 1);
            for (Coordinate coord : crossSection(centerX, centerZ, heading)) {
                coords.add(coord);
            }
        }
        return new ArrayList<>(coords);
    }

    private List<Coordinate> crossSection(int centerX, int centerZ, Coordinate heading) {
        if (heading.x() != 0) {
            return List.of(
                    new Coordinate(centerX, centerZ - 1),
                    new Coordinate(centerX, centerZ),
                    new Coordinate(centerX, centerZ + 1)
            );
        }
        return List.of(
                new Coordinate(centerX - 1, centerZ),
                new Coordinate(centerX, centerZ),
                new Coordinate(centerX + 1, centerZ)
        );
    }

    private Coordinate headingVector(Double headingDegrees, String direction) {
        if (direction != null && !direction.isBlank()) {
            return switch (direction.trim().toLowerCase(Locale.ROOT)) {
                case "east", "e", "right" -> new Coordinate(1, 0);
                case "south", "s", "down" -> new Coordinate(0, -1);
                case "west", "w", "left" -> new Coordinate(-1, 0);
                default -> new Coordinate(0, 1);
            };
        }

        if (headingDegrees == null) {
            return new Coordinate(0, 1);
        }

        double radians = Math.toRadians(headingDegrees);
        int x = (int) Math.round(Math.sin(radians));
        int z = (int) Math.round(Math.cos(radians));

        if (Math.abs(x) >= Math.abs(z)) {
            return new Coordinate(Integer.signum(x), 0);
        }
        return new Coordinate(0, Integer.signum(z));
    }
}
