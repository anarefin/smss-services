package com.smss.chassis.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * smss-chassis#07 AC 3: Money persists to and reads from NUMERIC(18,2) unchanged through JPA (the
 * auto-applied {@link MoneyConverter}), on real PostgreSQL. Requires Docker; it does not skip.
 */
@Testcontainers
class MoneyPersistenceTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Entity(name = "LoanAmount")
    @Table(name = "loan_amount")
    public static class LoanAmount {
        @Id
        Long id;

        @Column(name = "principal", nullable = false, precision = 18, scale = 2)
        Money principal;

        @Column(name = "penalty", precision = 18, scale = 2)
        Money penalty;

        protected LoanAmount() {
        }

        LoanAmount(Long id, Money principal, Money penalty) {
            this.id = id;
            this.principal = principal;
            this.penalty = penalty;
        }
    }

    private static EntityManagerFactory emf;

    @BeforeAll
    static void schemaAndJpa() throws SQLException {
        try (Connection c = jdbc(); Statement s = c.createStatement()) {
            // The column type every service's Flyway migration uses for money (D-28).
            s.execute("CREATE TABLE loan_amount (id BIGINT PRIMARY KEY, principal NUMERIC(18,2) NOT NULL,"
                    + " penalty NUMERIC(18,2))");
        }
        emf = new PersistenceConfiguration("money-test")
                .managedClass(LoanAmount.class)
                .managedClass(MoneyConverter.class)
                .property(PersistenceConfiguration.JDBC_URL, POSTGRES.getJdbcUrl())
                .property(PersistenceConfiguration.JDBC_USER, POSTGRES.getUsername())
                .property(PersistenceConfiguration.JDBC_PASSWORD, POSTGRES.getPassword())
                .property(PersistenceConfiguration.SCHEMAGEN_DATABASE_ACTION, "none")
                .property("hibernate.hbm2ddl.auto", "validate")
                .createEntityManagerFactory();
    }

    @AfterAll
    static void close() {
        if (emf != null) {
            emf.close();
        }
    }

    private static Connection jdbc() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static void persist(LoanAmount row) {
        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            em.persist(row);
            em.getTransaction().commit();
        } finally {
            em.close();
        }
    }

    private static LoanAmount find(long id) {
        EntityManager em = emf.createEntityManager();
        try {
            return em.find(LoanAmount.class, id);
        } finally {
            em.close();
        }
    }

    @Test
    void CH07_persistsToAndReadsFromNumeric18_2Unchanged() throws SQLException {
        List<String> values = List.of("184600.00", "0.01", "-0.15", "9999999999999999.99", "-9999999999999999.99", "0.00");
        long id = 1;
        for (String v : values) {
            persist(new LoanAmount(id, Money.parse(v), null));
            LoanAmount read = find(id);
            assertEquals(Money.parse(v), read.principal, v);
            assertEquals(v, read.principal.toString(), v);
            assertNull(read.penalty);
            try (Connection c = jdbc(); Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT principal, penalty FROM loan_amount WHERE id = " + id)) {
                rs.next();
                assertEquals(new BigDecimal(v), rs.getBigDecimal(1), v);
                assertNull(rs.getBigDecimal(2));
            }
            id++;
        }
        persist(new LoanAmount(100L, Money.parse("1.00"), Money.parse("250.50")));
        assertEquals("250.50", find(100L).penalty.toString());
    }

    @Test
    void CH07_overflowIsRejectedBeforeAndAtTheColumn() throws SQLException {
        // The type refuses an amount that NUMERIC(18,2) could not hold...
        assertThrows(ArithmeticException.class, () -> Money.parse("9999999999999999.99").plus(Money.parse("0.01")));
        // ...and the column refuses one written around the type, so nothing is silently truncated.
        try (Connection c = jdbc(); Statement s = c.createStatement()) {
            assertThrows(SQLException.class,
                    () -> s.execute("INSERT INTO loan_amount (id, principal) VALUES (900, 10000000000000000.00)"));
        }
    }
}
