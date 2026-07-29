package com.brickback.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;


@Entity
@Table(name = "password_reset")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PasswordReset {


    @Id
    @Column(name = "user_id", unique = true, nullable = false)
    private int userId;

    @Column(name = "token", unique = true, nullable = false)
    private String token;

    @Column(name = "date", nullable = false)
    private LocalDateTime date;

    @Column(name= "address", nullable = false)
    private String address;
}
