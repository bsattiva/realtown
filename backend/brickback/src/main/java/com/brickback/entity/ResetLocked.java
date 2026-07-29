package com.brickback.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "reset_locked")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResetLocked {
    @Id
    @Column(name = "address", unique = false, nullable = false)
    private String address;

    @Column(name = "locked", nullable = false)
    private boolean locked;
}
