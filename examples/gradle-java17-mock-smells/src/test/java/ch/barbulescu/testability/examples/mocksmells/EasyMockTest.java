package ch.barbulescu.testability.examples.mocksmells;

import org.junit.jupiter.api.Test;

import static org.easymock.EasyMock.expectLastCall;
import static org.easymock.EasyMock.mock;
import static org.easymock.EasyMock.replay;
import static org.easymock.EasyMock.verify;

/** A mock from another library: on the classpath, but not counted as a mock. */
class EasyMockTest {

    @Test
    void verifiesACallWithEasyMock() {
        Runnable callback = mock(Runnable.class);
        callback.run();
        expectLastCall();
        replay(callback);

        callback.run();

        verify(callback);
    }
}
