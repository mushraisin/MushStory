package dev.mce.runtime.scene;

import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;

/** What is wrong with a scene goes to the log one time, not at every tick. */
final class Once {
    private final Logger log;
    private final Set<String> told = new HashSet<>();

    Once(Logger log) {
        this.log = log;
    }

    void warn(String code, String detail) {
        if (told.add(code + "|" + detail)) log.warn("[{}] {}", code, detail);
    }

    void clear() {
        told.clear();
    }
}
