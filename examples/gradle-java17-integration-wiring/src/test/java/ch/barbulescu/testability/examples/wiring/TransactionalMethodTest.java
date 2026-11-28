package ch.barbulescu.testability.examples.wiring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** One test runs in a transaction that Spring rolls back after it, so its row never commits. */
@SpringBootTest
class TransactionalMethodTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Transactional
    void writesInsideARolledBackTransaction() {
        jdbc.execute("create table if not exists visit (id int)");
        jdbc.update("insert into visit values (1)");
        assertEquals(1, jdbc.queryForObject("select count(*) from visit", Integer.class));
    }
}
