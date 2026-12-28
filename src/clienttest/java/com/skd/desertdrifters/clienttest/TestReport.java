package com.skd.desertdrifters.clienttest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects the test results and rewrites report.json (Gson) and report.md in the results
 * directory after every single test, so a stuck or hard-killed client still leaves a
 * usable report behind. {@code finished} stays false until the run reaches its end.
 */
public class TestReport {

    public static final String PASS = "PASS";
    public static final String FAIL = "FAIL";
    public static final String RUNNING = "RUNNING";
    public static final String ABORTED = "ABORTED";

    private final Path resultsDir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final List<TestEntry> tests = new ArrayList<>();
    private boolean finished;
    private boolean aborted;

    public TestReport(Path resultsDir) {
        this.resultsDir = resultsDir;
    }

    public synchronized TestEntry begin(String id, String name) {
        TestEntry entry = new TestEntry(id, name);
        tests.add(entry);
        return entry;
    }

    public synchronized void markAborted(String note) {
        aborted = true;
        TestEntry entry = new TestEntry("ABORT", "run aborted");
        entry.status = ABORTED;
        entry.checks.add("aborted: " + note);
        tests.add(entry);
        write();
    }

    public synchronized void finish() {
        finished = true;
        write();
    }

    public synchronized void write() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("finished", finished);
        data.put("aborted", aborted);
        data.put("passed", count(PASS));
        data.put("failed", count(FAIL));
        data.put("tests", tests);
        try {
            Files.writeString(resultsDir.resolve("report.json"), gson.toJson(data), StandardCharsets.UTF_8);
            Files.writeString(resultsDir.resolve("report.md"), toMarkdown(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write the test report", e);
        }
    }

    private int count(String status) {
        int total = 0;
        for (TestEntry test : tests) {
            if (test.status.equals(status)) {
                total++;
            }
        }
        return total;
    }

    private String toMarkdown() {
        StringBuilder markdown = new StringBuilder();
        markdown.append("# Desert Drifters client test report\n\n");
        markdown.append("finished: ").append(finished)
            .append(" | aborted: ").append(aborted)
            .append(" | passed: ").append(count(PASS))
            .append(" | failed: ").append(count(FAIL)).append("\n\n");
        markdown.append("| id | name | status | duration ms |\n|---|---|---|---|\n");
        for (TestEntry test : tests) {
            markdown.append("| ").append(test.id)
                .append(" | ").append(test.name)
                .append(" | ").append(test.status)
                .append(" | ").append(test.durationMs).append(" |\n");
        }
        markdown.append('\n');
        for (TestEntry test : tests) {
            markdown.append("## ").append(test.id).append(' ').append(test.name)
                .append(" (").append(test.status).append(")\n\n");
            for (String check : test.checks) {
                markdown.append("- ").append(check).append('\n');
            }
            if (test.error != null) {
                markdown.append("- error: ").append(test.error).append('\n');
            }
            markdown.append('\n');
        }
        return markdown.toString();
    }

    /** One test in the report. Its fields are the serialized JSON shape. */
    public static class TestEntry {

        public final String id;
        public final String name;
        public String status = RUNNING;
        public long durationMs;
        public final List<String> checks = new ArrayList<>();
        public String error;

        private boolean anyCheckFailed;

        TestEntry(String id, String name) {
            this.id = id;
            this.name = name;
        }

        /**
         * Records one check line of the shape "check: measured value (expected ...)".
         * The measured value is always part of the line, so no check ever shows a pass
         * without the number behind it.
         */
        public void check(String name, String measured, String expected, boolean passed) {
            checks.add(name + ": " + measured + " (expected " + expected + ")");
            if (!passed) {
                anyCheckFailed = true;
            }
        }

        public void pass() {
            status = anyCheckFailed ? FAIL : PASS;
        }

        public void fail(Throwable throwable) {
            anyCheckFailed = true;
            error = throwable == null ? "unknown error" : throwable.toString();
            status = FAIL;
        }
    }
}
