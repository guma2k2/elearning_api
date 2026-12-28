package com.backend.elearning;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** An empty database of its own on a server that all tests share, because starting a server takes seconds. */
public class TestDatabase extends PostgreSQLContainer {

    private static final String IMAGE = "postgres:15";
    private static final AtomicInteger CREATED = new AtomicInteger();

    // Every Spring context keeps its connections open until the end, so the default of 100 is too low.
    private static final PostgreSQLContainer SERVER =
            new PostgreSQLContainer(IMAGE).withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=500");

    private final String name = "test_" + CREATED.incrementAndGet();
    private boolean created;

    public TestDatabase() {
        super(IMAGE);
    }

    @Override
    public synchronized void start() {
        if (created) {
            return;
        }
        SERVER.start();
        new JdbcTemplate(new DriverManagerDataSource(SERVER.getJdbcUrl(), SERVER.getUsername(), SERVER.getPassword()))
                .execute("create database " + name);
        created = true;
    }

    /** Other tests still use the server. Testcontainers removes it when the tests end. */
    @Override
    public void stop() {}

    @Override
    public String getJdbcUrl() {
        return "jdbc:postgresql://%s:%d/%s".formatted(SERVER.getHost(), SERVER.getMappedPort(POSTGRESQL_PORT), name);
    }
}
