package com.brickback.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.persistence.Id;

import java.time.LocalDateTime;

@Entity
@Table(name = "error")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ErrorTable {
    @Id
    @Column(name = "user_id", nullable = false)
    private int userId;

    @Column(name = "date", nullable = false)
    private LocalDateTime date;

    @Column(name = "error", nullable = false)
    private String error;
}
