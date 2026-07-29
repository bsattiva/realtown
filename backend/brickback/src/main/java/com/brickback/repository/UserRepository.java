package com.brickback.repository;


import com.brickback.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findById(int id);
    Optional<User> findByEncryptedEmail(String encryptedEmail);
    Optional<User> findByEncryptedUsername(String encryptedUsername);
    Optional<User> findByUserId(UUID userId);
    Optional<User> findByHashedEmail(String hashedEmail);
    Optional<User> findFirstByHashedEmailOrderByIdDesc(String hashedEmail);
    List<User> findAllByHashedEmail(String hashedEmail);

}
