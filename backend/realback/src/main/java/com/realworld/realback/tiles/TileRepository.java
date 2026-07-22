package com.realworld.realback.tiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TileRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public TileRepository(NamedParameterJdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<TileResponse> findTiles(List<Coordinate> coordinates) {
        if (coordinates.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Object> params = new HashMap<>();
        StringBuilder conditions = new StringBuilder();
        for (int i = 0; i < coordinates.size(); i++) {
            if (i > 0) {
                conditions.append(" or ");
            }
            conditions.append("(coord_x = :x").append(i).append(" and coord_z = :z").append(i).append(")");
            params.put("x" + i, coordinates.get(i).x());
            params.put("z" + i, coordinates.get(i).z());
        }

        String sql = """
                select wt.id, wt.uuid, wt.coord_x, wt.coord_z, wt.layout_id, tl.uuid as layout_uuid,
                       wt.rotation_degrees, wt.name, wt.user_id,
                       wt.status, wt.variant, wt.created_at, wt.updated_at
                from world_tiles wt
                join tile_layouts tl on tl.id = wt.layout_id
                where wt.status = 'published'
                  and (%s)
                order by wt.coord_z, wt.coord_x
                """.formatted(conditions.toString().replace("coord_x", "wt.coord_x").replace("coord_z", "wt.coord_z"));

        return jdbcTemplate.query(sql, params, tileRowMapper());
    }

    public List<TileLayoutResponse> findLayouts(List<Long> layoutIds) {
        if (layoutIds.isEmpty()) {
            return Collections.emptyList();
        }

        String sql = """
                select id, uuid, schema_version, name, layout, author_id, created_at, updated_at
                from tile_layouts
                where id in (:layoutIds)
                order by id
                """;

        return jdbcTemplate.query(
                sql,
                new MapSqlParameterSource("layoutIds", layoutIds),
                layoutRowMapper()
        );
    }

    public List<BuildingResponse> findBuildings(List<Long> tileIds) {
        if (tileIds.isEmpty()) {
            return Collections.emptyList();
        }

        String sql = """
                select b.id, b.uuid, b.tile_id, wt.uuid as tile_uuid, b.model_key, b.house_number,
                       b.name, b.owner_user_id, b.occupancy_type, b.position_x, b.position_z,
                       b.rotation_degrees, b.variant, b.created_at, b.updated_at
                from buildings b
                join world_tiles wt on wt.id = b.tile_id
                where b.tile_id in (:tileIds)
                order by b.tile_id, b.id
                """;

        return jdbcTemplate.query(
                sql,
                new MapSqlParameterSource("tileIds", tileIds),
                buildingRowMapper()
        );
    }

    public List<BuildingUnitResponse> findBuildingUnits(List<Long> buildingIds) {
        if (buildingIds.isEmpty()) {
            return Collections.emptyList();
        }

        String sql = """
                select bu.id, bu.uuid, bu.building_id, b.uuid as building_uuid, bu.unit_number,
                       bu.name, bu.owner_user_id, bu.occupancy_type, bu.variant, bu.created_at, bu.updated_at
                from building_units bu
                join buildings b on b.id = bu.building_id
                where bu.building_id in (:buildingIds)
                order by bu.building_id, bu.unit_number nulls last, bu.id
                """;

        return jdbcTemplate.query(
                sql,
                new MapSqlParameterSource("buildingIds", buildingIds),
                buildingUnitRowMapper()
        );
    }

    private RowMapper<TileResponse> tileRowMapper() {
        return (rs, rowNum) -> new TileResponse(
                rs.getLong("id"),
                getUuid(rs, "uuid"),
                new Coordinate(rs.getInt("coord_x"), rs.getInt("coord_z")),
                rs.getLong("layout_id"),
                getUuid(rs, "layout_uuid"),
                rs.getInt("rotation_degrees"),
                rs.getString("name"),
                getInteger(rs, "user_id"),
                rs.getString("status"),
                readJson(rs, "variant"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class)
        );
    }

    private RowMapper<TileLayoutResponse> layoutRowMapper() {
        return (rs, rowNum) -> new TileLayoutResponse(
                rs.getLong("id"),
                getUuid(rs, "uuid"),
                rs.getInt("schema_version"),
                rs.getString("name"),
                readJson(rs, "layout"),
                getInteger(rs, "author_id"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class)
        );
    }

    private RowMapper<BuildingResponse> buildingRowMapper() {
        return (rs, rowNum) -> new BuildingResponse(
                rs.getLong("id"),
                getUuid(rs, "uuid"),
                rs.getLong("tile_id"),
                getUuid(rs, "tile_uuid"),
                rs.getString("model_key"),
                getInteger(rs, "house_number"),
                rs.getString("name"),
                getInteger(rs, "owner_user_id"),
                rs.getInt("occupancy_type"),
                rs.getBigDecimal("position_x"),
                rs.getBigDecimal("position_z"),
                rs.getInt("rotation_degrees"),
                readJson(rs, "variant"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class)
        );
    }

    private RowMapper<BuildingUnitResponse> buildingUnitRowMapper() {
        return (rs, rowNum) -> new BuildingUnitResponse(
                rs.getLong("id"),
                getUuid(rs, "uuid"),
                rs.getLong("building_id"),
                getUuid(rs, "building_uuid"),
                getInteger(rs, "unit_number"),
                rs.getString("name"),
                getInteger(rs, "owner_user_id"),
                rs.getInt("occupancy_type"),
                readJson(rs, "variant"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class)
        );
    }

    private JsonNode readJson(ResultSet rs, String column) throws SQLException {
        try {
            return objectMapper.readTree(rs.getString(column));
        } catch (Exception ex) {
            throw new SQLException("Unable to read JSON column " + column, ex);
        }
    }

    private Integer getInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private UUID getUuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }
}
