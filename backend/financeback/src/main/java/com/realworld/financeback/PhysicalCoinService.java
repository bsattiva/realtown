package com.realworld.financeback;

import java.sql.ResultSet;
import java.time.OffsetDateTime;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

@Service
public class PhysicalCoinService {
    private final JdbcTemplate jdbcTemplate;
    private final long shareUnitsPerCoin;

    public PhysicalCoinService(
            JdbcTemplate jdbcTemplate,
            @Value("${finance.share-units-per-coin}") long shareUnitsPerCoin
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.shareUnitsPerCoin = shareUnitsPerCoin;
    }

    public long countActiveCoins(UUID ownerUuid) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.coins
                where owner_uuid = ?::uuid
                  and status = 'active'
                """, Long.class, ownerUuid);
        return count == null ? 0 : count;
    }

    public EmissionExecutionResult mintCoins(UUID ownerUuid, UUID createdFromTransactionId, long amount) {
        long remaining = amount;
        long emitted = 0;
        long unlockedTiles = 0;

        while (remaining > 0) {
            TileRow tile = nextTileForEmission();
            if (!tile.financed()) {
                jdbcTemplate.update("update world_tiles set financed = true, updated_at = now() where id = ?", tile.id());
                unlockedTiles += 1;
            }

            long emittedFromTile = mintFromTile(ownerUuid, createdFromTransactionId, tile, remaining);
            if (emittedFromTile <= 0) {
                if (tile.financed()) {
                    throw new IllegalStateException("No issuable sectors found for tile " + tile.uuid());
                }
                continue;
            }

            emitted += emittedFromTile;
            remaining -= emittedFromTile;
        }

        return new EmissionExecutionResult(emitted, unlockedTiles);
    }

    public void transferActiveCoins(UUID fromOwnerUuid, UUID toOwnerUuid, UUID transactionId, long amount) {
        List<UUID> coinIds = jdbcTemplate.queryForList("""
                select id
                from finance.coins
                where owner_uuid = ?::uuid
                  and status = 'active'
                order by created_at, id
                limit ?
                for update
                """,
                new Object[]{fromOwnerUuid, amount},
                new int[]{Types.OTHER, Types.BIGINT},
                UUID.class
        );

        if (coinIds.size() != amount) {
            throw new IllegalArgumentException("Insufficient physical coins for owner " + fromOwnerUuid);
        }

        for (UUID coinId : coinIds) {
            jdbcTemplate.update("""
                    insert into finance.coin_ownership_events (
                        coin_id, transaction_id, from_owner_uuid, to_owner_uuid
                    )
                    values (?, ?, ?::uuid, ?::uuid)
                    """,
                    new Object[]{coinId, transactionId, fromOwnerUuid, toOwnerUuid},
                    new int[]{Types.OTHER, Types.OTHER, Types.OTHER, Types.OTHER}
            );
            jdbcTemplate.update("""
                    update finance.coins
                    set owner_uuid = ?::uuid,
                        updated_at = now()
                    where id = ?
                    """,
                    new Object[]{toOwnerUuid, coinId},
                    new int[]{Types.OTHER, Types.OTHER}
            );
        }
    }

    public void moveActiveCoinsToCash(UUID fromOwnerUuid, UUID cashNoteId, UUID transactionId, long amount) {
        List<CoinRow> coins = activeCoinsForOwner(fromOwnerUuid, amount);
        if (coins.size() != amount) {
            throw new IllegalArgumentException("Insufficient physical coins for owner " + fromOwnerUuid);
        }

        for (CoinRow coin : coins) {
            insertOwnershipEvent(coin.id(), transactionId, fromOwnerUuid, cashNoteId);
            jdbcTemplate.update("""
                    insert into finance.cash_coins (
                        id, cash_note_id, sector_id, share_units, status,
                        created_from_transaction_id, moved_to_cash_transaction_id,
                        created_at, updated_at
                    )
                    values (?, ?, ?, ?, 'active', ?, ?, ?, now())
                    """,
                    new Object[]{
                            coin.id(),
                            cashNoteId,
                            coin.sectorId(),
                            coin.shareUnits(),
                            coin.createdFromTransactionId(),
                            transactionId,
                            coin.createdAt()
                    },
                    new int[]{
                            Types.OTHER,
                            Types.OTHER,
                            Types.OTHER,
                            Types.BIGINT,
                            Types.OTHER,
                            Types.OTHER,
                            Types.TIMESTAMP_WITH_TIMEZONE
                    }
            );
            jdbcTemplate.update("delete from finance.coins where id = ?", coin.id());
        }
    }

    public void moveCashCoinsToActiveOwner(UUID cashNoteId, UUID toOwnerUuid, UUID transactionId, long amount) {
        List<CashCoinRow> cashCoins = activeCashCoins(cashNoteId, amount);
        if (cashCoins.size() != amount) {
            throw new IllegalArgumentException("Cash note does not contain enough physical coins");
        }

        for (CashCoinRow cashCoin : cashCoins) {
            insertOwnershipEvent(cashCoin.id(), transactionId, cashNoteId, toOwnerUuid);
            jdbcTemplate.update("""
                    insert into finance.coins (
                        id, sector_id, owner_uuid, share_units, status,
                        created_from_transaction_id, spent_in_transaction_id,
                        created_at, updated_at
                    )
                    values (?, ?, ?::uuid, ?, 'active', ?, null, ?, now())
                    """,
                    new Object[]{
                            cashCoin.id(),
                            cashCoin.sectorId(),
                            toOwnerUuid,
                            cashCoin.shareUnits(),
                            cashCoin.createdFromTransactionId(),
                            cashCoin.createdAt()
                    },
                    new int[]{
                            Types.OTHER,
                            Types.OTHER,
                            Types.OTHER,
                            Types.BIGINT,
                            Types.OTHER,
                            Types.TIMESTAMP_WITH_TIMEZONE
                    }
            );
            jdbcTemplate.update("delete from finance.cash_coins where id = ?", cashCoin.id());
        }
    }

    public void moveCashCoinsToCash(UUID fromCashNoteId, UUID toCashNoteId, UUID transactionId, long amount) {
        List<CashCoinRow> cashCoins = activeCashCoins(fromCashNoteId, amount);
        if (cashCoins.size() != amount) {
            throw new IllegalArgumentException("Cash note does not contain enough physical coins");
        }

        for (CashCoinRow cashCoin : cashCoins) {
            insertOwnershipEvent(cashCoin.id(), transactionId, fromCashNoteId, toCashNoteId);
            jdbcTemplate.update("""
                    update finance.cash_coins
                    set cash_note_id = ?,
                        moved_to_cash_transaction_id = ?,
                        updated_at = now()
                    where id = ?
                    """,
                    new Object[]{toCashNoteId, transactionId, cashCoin.id()},
                    new int[]{Types.OTHER, Types.OTHER, Types.OTHER}
            );
        }
    }

    public long countActiveCashCoins(UUID cashNoteId) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.cash_coins
                where cash_note_id = ?
                  and status = 'active'
                """, Long.class, cashNoteId);
        return count == null ? 0 : count;
    }

    private TileRow nextTileForEmission() {
        return jdbcTemplate.query("""
                select wt.id, wt.uuid, wt.financed
                from world_tiles wt
                where wt.status = 'published'
                  and (
                    wt.financed = false
                    or exists (
                        select 1
                        from generate_series(0, 119) as z(coin_z)
                        cross join generate_series(0, 119) as x(coin_x)
                        where not exists (
                            select 1
                            from tile_coin_sectors s
                            where s.tile_uuid = wt.uuid
                              and s.coin_x = x.coin_x
                              and s.coin_z = z.coin_z
                        )
                        limit 1
                    )
                  )
                order by
                  case when wt.financed then 0 else 1 end,
                  (wt.coord_x * wt.coord_x + wt.coord_z * wt.coord_z),
                  wt.coord_z,
                  wt.coord_x
                limit 1
                for update of wt
                """, tileRowMapper()).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No published tiles available for emission"));
    }

    private List<CoinRow> activeCoinsForOwner(UUID ownerUuid, long amount) {
        return jdbcTemplate.query("""
                select id, sector_id, share_units, created_from_transaction_id, created_at
                from finance.coins
                where owner_uuid = ?::uuid
                  and status = 'active'
                order by created_at, id
                limit ?
                for update
                """,
                (rs, rowNum) -> new CoinRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("sector_id", UUID.class),
                        rs.getLong("share_units"),
                        rs.getObject("created_from_transaction_id", UUID.class),
                        rs.getObject("created_at", OffsetDateTime.class)
                ),
                ownerUuid,
                amount
        );
    }

    private List<CashCoinRow> activeCashCoins(UUID cashNoteId, long amount) {
        return jdbcTemplate.query("""
                select id, sector_id, share_units, created_from_transaction_id, created_at
                from finance.cash_coins
                where cash_note_id = ?
                  and status = 'active'
                order by created_at, id
                limit ?
                for update
                """,
                (rs, rowNum) -> new CashCoinRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("sector_id", UUID.class),
                        rs.getLong("share_units"),
                        rs.getObject("created_from_transaction_id", UUID.class),
                        rs.getObject("created_at", OffsetDateTime.class)
                ),
                cashNoteId,
                amount
        );
    }

    private void insertOwnershipEvent(UUID coinId, UUID transactionId, UUID fromOwnerUuid, UUID toOwnerUuid) {
        jdbcTemplate.update("""
                insert into finance.coin_ownership_events (
                    coin_id, transaction_id, from_owner_uuid, to_owner_uuid
                )
                values (?, ?, ?::uuid, ?::uuid)
                """,
                new Object[]{coinId, transactionId, fromOwnerUuid, toOwnerUuid},
                new int[]{Types.OTHER, Types.OTHER, Types.OTHER, Types.OTHER}
        );
    }

    private long mintFromTile(UUID ownerUuid, UUID transactionId, TileRow tile, long amount) {
        Long emitted = jdbcTemplate.queryForObject("""
                with positions as (
                    select x.coin_x, z.coin_z
                    from generate_series(0, 119) as z(coin_z)
                    cross join generate_series(0, 119) as x(coin_x)
                    where not exists (
                        select 1
                        from tile_coin_sectors s
                        where s.tile_uuid = ?::uuid
                          and s.coin_x = x.coin_x
                          and s.coin_z = z.coin_z
                    )
                    order by z.coin_z, x.coin_x
                    limit ?
                ),
                inserted_sectors as (
                    insert into tile_coin_sectors (tile_id, tile_uuid, coin_x, coin_z)
                    select ?, ?::uuid, coin_x, coin_z
                    from positions
                    returning id
                ),
                inserted_coins as (
                    insert into finance.coins (
                        sector_id, owner_uuid, share_units, created_from_transaction_id
                    )
                    select id, ?::uuid, ?, ?::uuid
                    from inserted_sectors
                    returning id
                ),
                inserted_events as (
                    insert into finance.coin_ownership_events (
                        coin_id, transaction_id, from_owner_uuid, to_owner_uuid
                    )
                    select id, ?::uuid, null, ?::uuid
                    from inserted_coins
                    returning id
                )
                select count(*) from inserted_events
                """,
                new Object[]{
                        tile.uuid(),
                        amount,
                        tile.id(),
                        tile.uuid(),
                        ownerUuid,
                        shareUnitsPerCoin,
                        transactionId,
                        transactionId,
                        ownerUuid
                },
                new int[]{
                        Types.OTHER,
                        Types.BIGINT,
                        Types.BIGINT,
                        Types.OTHER,
                        Types.OTHER,
                        Types.BIGINT,
                        Types.OTHER,
                        Types.OTHER,
                        Types.OTHER
                },
                Long.class
        );

        return emitted == null ? 0 : emitted;
    }

    private RowMapper<TileRow> tileRowMapper() {
        return (ResultSet rs, int rowNum) -> new TileRow(
                rs.getLong("id"),
                rs.getObject("uuid", UUID.class),
                rs.getBoolean("financed")
        );
    }

    private record CoinRow(
            UUID id,
            UUID sectorId,
            long shareUnits,
            UUID createdFromTransactionId,
            OffsetDateTime createdAt
    ) {
    }

    private record CashCoinRow(
            UUID id,
            UUID sectorId,
            long shareUnits,
            UUID createdFromTransactionId,
            OffsetDateTime createdAt
    ) {
    }
}
