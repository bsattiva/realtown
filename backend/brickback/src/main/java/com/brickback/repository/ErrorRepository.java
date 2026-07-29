package com.brickback.repository;

import com.brickback.entity.ErrorTable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

public interface ErrorRepository   extends JpaRepository<ErrorTable, Long> {
    Optional<ErrorTable> findByUserId(int id);

    @Modifying
    @Transactional
    @Query("DELETE FROM ErrorTable p WHERE p.date < :cutoff")
    void deleteAllExpired(@Param("cutoff") LocalDateTime cutoff);
}
