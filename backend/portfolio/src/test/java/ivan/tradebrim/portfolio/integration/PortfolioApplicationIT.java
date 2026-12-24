package ivan.tradebrim.portfolio.integration;

import ivan.tradebrim.portfolio.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PortfolioApplicationIT {

	@Test
	void contextLoads() {
	}

}
