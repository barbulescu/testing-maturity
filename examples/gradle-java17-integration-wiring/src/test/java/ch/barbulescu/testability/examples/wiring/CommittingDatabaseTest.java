package ch.barbulescu.testability.examples.wiring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Commit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@code @JdbcTest} runs each test in a transaction; {@code @Commit} keeps what it wrote. */
@JdbcTest
@Commit
class CommittingDatabaseTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void writesAndCommits() {
        jdbc.execute("create table if not exists greeting (text varchar(20))");
        jdbc.update("insert into greeting values ('hello')");
        assertEquals(1, jdbc.queryForObject("select count(*) from greeting where text = 'hello'", Integer.class));
    }
}
