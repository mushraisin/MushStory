package dev.mce.data.validate;

import java.util.List;

/** Result of one load: every issue plus counters for "/mce validate" and the editor console. */
public record ValidationReport(List<Issue> issues, int files, long millis) {
    public static final ValidationReport EMPTY = new ValidationReport(List.of(), 0, 0);

    public ValidationReport {
        issues = List.copyOf(issues);
    }

    public long count(Severity severity) {
        return issues.stream().filter(i -> i.severity() == severity).count();
    }

    public boolean hasErrors() {
        return count(Severity.ERROR) > 0;
    }
}
