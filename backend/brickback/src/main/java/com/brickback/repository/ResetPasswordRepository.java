package com.brickback.repository;

import com.brickback.entity.PasswordReset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;


import java.time.LocalDateTime;


import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;


public interface ResetPasswordRepository extends JpaRepository<PasswordReset, Integer> {
    Optional<PasswordReset> findByUserId(int userId);
    Optional<PasswordReset> findFirstByUserIdOrderByDateDesc(int userId);
    Optional<PasswordReset> findByToken(String token);

    List<PasswordReset> findByAddress(String address);

    @Modifying
    @Transactional
    @Query("DELETE FROM PasswordReset p WHERE p.date < :cutoff")
    void deleteAllExpired(@Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Transactional
    @Query("DELETE FROM PasswordReset p WHERE p.userId = :userId")
    void deleteByUserId(@Param("userId") int userId);

}
