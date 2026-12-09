package com.adres.urgencias;

import com.adres.urgencias.persistence.EmbeddedPostgresConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** The whole application starts on PostgreSQL with the real migrations (ADR-0010). */
@SpringBootTest
@Import(EmbeddedPostgresConfiguration.class)
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
