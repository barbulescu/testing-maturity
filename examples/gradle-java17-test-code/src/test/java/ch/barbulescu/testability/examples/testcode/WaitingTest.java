package ch.barbulescu.testability.examples.testcode;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Two tests wait a fixed time for work in the background, one waits for it to be done. */
class WaitingTest {

    private final CompletableFuture<Integer> work = CompletableFuture.supplyAsync(() -> new Calculator().divide(4, 2));

    @Test
    void sleepsBeforeChecking() throws InterruptedException {
        Thread.sleep(50);
        // join() rather than isDone(): the example must pass however slow the machine is.
        assertEquals(2, work.join());
    }

    @Test
    void sleepsInAHelperBeforeChecking() throws InterruptedException {
        pause();
        assertEquals(2, work.join());
    }

    @Test
    void waitsUntilDone() {
        await().atMost(5, SECONDS).until(work::isDone);
    }

    private static void pause() throws InterruptedException {
        TimeUnit.MILLISECONDS.sleep(50);
    }
}
