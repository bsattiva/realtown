package com.realworld.financeback;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FinancebackApplication {
    public static void main(String[] args) {
        SpringApplication.run(FinancebackApplication.class, args);
    }
}
