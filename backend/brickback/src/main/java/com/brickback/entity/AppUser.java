package com.brickback.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "user_table")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String keycloakId;
    private String email;
    private String name;
    private boolean active;

    public AppUser(String keycloakId, String email, String name, boolean active) {
        this.keycloakId = keycloakId;
        this.email = email;
        this.name = name;
        this.active = active;
    }

    public void testSetters() {
        this.setEmail("test@example.com");
    }
}
