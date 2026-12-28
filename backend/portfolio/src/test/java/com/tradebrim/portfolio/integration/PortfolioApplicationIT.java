package com.tradebrim.portfolio.integration;

import com.tradebrim.portfolio.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class PortfolioApplicationIT {

	@Test
	void contextLoads() {
	}

}
