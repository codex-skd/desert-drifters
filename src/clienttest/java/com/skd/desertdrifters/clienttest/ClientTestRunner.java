package com.skd.desertdrifters.clienttest;

/**
 * Runs the whole test suite sequentially on the dd-clienttest thread. Every test runs in
 * its own try/catch, so one failing test does not stop the next; aborts and the final
 * cleanup are handled here. In the finally, the config is restored, the report is marked
 * finished and the client stops itself.
 */
public class ClientTestRunner {

    private final TestContext context;

    public ClientTestRunner(TestContext context) {
        this.context = context;
    }

    @FunctionalInterface
    private interface TestBody {
        void run(TestContext context, TestReport.TestEntry entry);
    }

    public void run() {
        try {
            try {
                try {
                    context.createWorld();
                } catch (AbortedException aborted) {
                    throw aborted;
                } catch (Throwable t) {
                    // Nothing can be tested without a world: record the failure and stop.
                    TestReport.TestEntry setup = context.report().begin("T00", "world_setup");
                    setup.fail(t);
                    context.report().write();
                    return;
                }
                runTests();
            } catch (AbortedException aborted) {
                context.report().markAborted(
                    "The run stopped early because an ABORT file appeared in the results directory");
            }
        } finally {
            context.finish();
        }
    }

    private void runTests() {
        runTest("T01", "render_sizes", VisualTests::renderSizes);
        runTest("T02", "roll_and_squash", VisualTests::rollAndSquash);
        runTest("T03", "fade", VisualTests::fade);
        runTest("T04", "position_sync", SyncTests::positionSync);
        runTest("T05", "natural_spawning", SpawnTests::naturalSpawning);
        runTest("T06", "crops", InteractionTests::crops);
        runTest("T07", "name_tag", InteractionTests::nameTag);
        runTest("T08", "loot", InteractionTests::loot);
    }

    private void runTest(String id, String name, TestBody body) {
        TestReport.TestEntry entry = context.report().begin(id, name);
        long start = System.currentTimeMillis();
        try {
            context.prepareForTest();
            body.run(context, entry);
            entry.pass();
        } catch (AbortedException aborted) {
            entry.fail(new AbortedException("Interrupted by the ABORT file while running " + id));
            throw aborted;
        } catch (Throwable t) {
            entry.fail(t);
        } finally {
            entry.durationMs = System.currentTimeMillis() - start;
            context.report().write();
        }
    }
}
