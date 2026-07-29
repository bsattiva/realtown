package com.brickback.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", unique = true, nullable = false)
    private UUID userId;

    @Column(name = "encrypted_username", nullable = false)
    private String encryptedUsername;

    @Column(name = "encrypted_password", nullable = false)
    private String encryptedPassword;

    @Column(name = "locked", nullable = false)
    private boolean locked = false;

    @Column(name = "created", nullable = false)
    private LocalDateTime created;

    @Column(name = "encrypted_email", nullable = false)
    private String encryptedEmail;

    @Column(name = "hash_email", nullable = false)
    private String hashedEmail;
}