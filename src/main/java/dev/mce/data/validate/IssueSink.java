package dev.mce.data.validate;

import java.util.ArrayList;
import java.util.List;

/** Collects issues during loading and validation. Not thread-safe; one per load. */
public final class IssueSink {
    private final List<Issue> issues = new ArrayList<>();

    public void add(Severity severity, String file, String path, String code, String message) {
        issues.add(new Issue(severity, file, path, code, message));
    }

    public FileScope file(String file) {
        return new FileScope(this, file);
    }

    public List<Issue> issues() {
        return List.copyOf(issues);
    }

    /** Issue helper bound to one file. */
    public record FileScope(IssueSink sink, String file) {
        public void error(String path, String code, String message) {
            sink.add(Severity.ERROR, file, path, code, message);
        }

        public void warn(String path, String code, String message) {
            sink.add(Severity.WARNING, file, path, code, message);
        }

        public void info(String path, String code, String message) {
            sink.add(Severity.INFO, file, path, code, message);
        }
    }
}
