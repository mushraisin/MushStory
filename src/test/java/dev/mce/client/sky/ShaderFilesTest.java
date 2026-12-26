package dev.mce.client.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** A uniform that a shared part of a shader needs and its list does not name is silently 0 in the game (D193). */
class ShaderFilesTest {
    private static final Path ALL = Path.of("src/main/resources/assets/mce/shaders");
    private static final Pattern PART = Pattern.compile("#moj_import <mce:(\\w+\\.glsl)>"),
            UNIFORM = Pattern.compile("(?m)^\\s*uniform\\s+(?!sampler)\\w+\\s+([^;]+);");

    @Test
    void everySharedUniformIsListed() throws IOException {
        TreeSet<String> missing = new TreeSet<>();
        List<Path> shaders;
        try (var files = Files.list(ALL.resolve("core"))) {
            shaders = files.filter(f -> f.toString().endsWith(".fsh")).toList();
        }
        for (Path f : shaders) {
            Path list = Path.of(f.toString().replace(".fsh", ".json"));
            if (!Files.exists(list)) continue;
            TreeSet<String> has = new TreeSet<>();
            JsonParser.parseString(Files.readString(list))
                    .getAsJsonObject()
                    .getAsJsonArray("uniforms")
                    .forEach(u -> has.add(u.getAsJsonObject().get("name").getAsString()));
            Matcher parts = PART.matcher(Files.readString(f));
            while (parts.find()) {
                Matcher u = UNIFORM.matcher(Files.readString(ALL.resolve("include").resolve(parts.group(1))));
                while (u.find())
                    for (String name : u.group(1).split(","))
                        if (!has.contains(name.trim())) missing.add(f.getFileName() + " " + name.trim());
            }
        }
        assertEquals(new TreeSet<String>(), missing);
    }
}
