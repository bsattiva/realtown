package com.brickback.brickback;

import com.brickback.controllers.ErrorService;
import com.brickback.utils.Helper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
public class ErrorLoggingTest {
    static {
        io.github.cdimascio.dotenv.Dotenv dotenv = io.github.cdimascio.dotenv.Dotenv.load();
        dotenv.entries().forEach(entry ->
                System.setProperty(entry.getKey(), entry.getValue())
        );
    }
    @Autowired
    private ErrorService errorService;

    @Test
    public void testErrorLogging() {
        int userId = 1; // Example user ID
        String errorMessage = "Test error: " + Helper.generateRandomString(10);
        errorService.logError(userId, errorMessage);

        // Retrieve the error message from the database and verify it was logged correctly
        String retrievedMessage = errorService.getErrorMessage(1); // Assuming the ID of the logged error is 1
        assert retrievedMessage.equals(errorMessage) : "Error message does not match";
    }
}
