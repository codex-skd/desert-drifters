package com.skd.desertdrifters.clienttest;

/**
 * Thrown when the launcher creates an ABORT file in the results directory, or when a
 * foreign Minecraft client appears while the tests run. It is deliberately re-thrown
 * through every test so it is never reported as a plain test failure.
 */
public class AbortedException extends RuntimeException {

    public AbortedException() {
        super("The test run was aborted");
    }

    public AbortedException(String message) {
        super(message);
    }
}
