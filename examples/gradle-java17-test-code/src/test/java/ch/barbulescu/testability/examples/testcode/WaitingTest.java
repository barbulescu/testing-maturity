package ch.barbulescu.testability.examples.testcode;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Two tests wait a fixed time for work in the background, one waits for it to be done. */
class WaitingTest {

    private final CompletableFuture<Integer> work = CompletableFuture.supplyAsync(() -> new Calculator().divide(4, 2));

    @Test
    void sleepsBeforeChecking() throws InterruptedException {
        Thread.sleep(50);
        assertTrue(work.isDone());
    }

    @Test
    void sleepsInAHelperBeforeChecking() throws InterruptedException {
        pause();
        assertTrue(work.isDone());
    }

    @Test
    void waitsUntilDone() {
        await().atMost(5, SECONDS).until(work::isDone);
    }

    private static void pause() throws InterruptedException {
        TimeUnit.MILLISECONDS.sleep(50);
    }
}
