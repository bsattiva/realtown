package com.brickback.controllers;

import com.brickback.entity.ErrorTable;
import com.brickback.repository.ErrorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ErrorService {

    @Autowired
    public ErrorService(ErrorRepository errorRepository) {
        this.errorRepository = errorRepository;
    }

    private final ErrorRepository errorRepository;

    public String getErrorMessage(int id) {
        return errorRepository.findByUserId(id)
                .map(ErrorTable::getError)
                .orElse("Unknown error");
    }

    public void logError(int userId, String errorMessage) {
        var error = new ErrorTable();
        error.setUserId(userId);
        error.setDate(LocalDateTime.now());
        error.setError(errorMessage);
        errorRepository.save(error);
    }




}
