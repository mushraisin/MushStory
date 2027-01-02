package dev.mce.arch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Veil (it comes inside Sable) reads every shader of every mod and writes it anew. It falls over a bare "return" and
 * makes a mistake of a loop that counts two things, so neither may be in ours.
 */
class ShadersTest {
    private static final Pattern BARE = Pattern.compile("\\breturn\\s*;"), TWO = Pattern.compile("\\bfor\\s*\\([^;]*;[^;]*;[^;(),]*,");

    @Test void everyShaderCanBeReadByVeil() throws IOException {
        List<String> bad = new ArrayList<>();
        try (var all = Files.walk(Path.of("src/main/resources/assets/mce/shaders"))) {
            for (Path p : all.filter(f -> f.toString().matches(".*\\.([fv]sh|glsl)")).toList()) {
                int n = 0;
                for (String line : Files.readAllLines(p)) {
                    n++;
                    String code = line.replaceAll("//.*", "");
                    if (BARE.matcher(code).find() || TWO.matcher(code).find()) bad.add(p.getFileName() + ":" + n);
                }
            }
        }
        assertEquals(List.of(), bad);
    }
}
