package com.brickback.repository;

import com.brickback.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;


public interface AppUserRepository extends JpaRepository<AppUser, Long> {
        Optional<AppUser> findByKeycloakId(String keycloakId);
    }

