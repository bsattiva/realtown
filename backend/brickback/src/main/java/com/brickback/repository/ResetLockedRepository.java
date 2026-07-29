package com.brickback.repository;
import com.brickback.entity.ResetLocked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;


public interface ResetLockedRepository  extends JpaRepository<ResetLocked, Long> {
    Optional<ResetLocked> findByAddress(String ip);

    @Query("SELECT r.locked FROM ResetLocked r WHERE r.address = :address")
    Optional<Boolean> findLockedByAddress(@Param("address") String address);



}
