package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.IntegrationTest;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Cross-module journey tests (docs/04-test-plan.md §4): the full {@link IntegrationTest} harness, but on a
 * <b>separate</b> in-memory H2 database ({@code bookworm_journeys}). Journeys commit real orders through the API
 * (paid in the test clock's month), which would otherwise leak into the shared module-test database and change
 * absolute expectations such as "Bestsellers this Month". All journey classes share this one cached context.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@IntegrationTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:bookworm_journeys;MODE=PostgreSQL;"
        + "DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
public @interface JourneyTest {
}
