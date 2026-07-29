package com.brickback.brickback;

import com.brickback.utils.HttpHelper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class BrickbackApplicationTests {

	@Test
	void contextLoads() {
	}

	@Test
	void testAdminLogin() {


		var token = HttpHelper.getAuthToken();
		assertNotNull(token);
		assertFalse(token.isEmpty());
	}



}
