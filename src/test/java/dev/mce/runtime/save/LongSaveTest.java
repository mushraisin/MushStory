package dev.mce.runtime.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** A text of the game holds 65535 bytes; the progress of a long story must survive being longer. */
class LongSaveTest {
    private static JsonObject part(int letters) {
        JsonObject o = new JsonObject();
        o.addProperty("text", "ї".repeat(letters));
        return o;
    }

    private static CompoundTag onDisk(JsonObject part) throws IOException {
        CompoundTag tag = new CompoundTag();
        StorySave.put(tag, "part", part);
        var out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray()), NbtAccounter.unlimitedHeap());
    }

    @Test
    void longPartsComeBackWhole() throws IOException {
        for (int n : new int[] {10, StorySave.SHORT, 300_000}) {
            assertEquals(part(n), StorySave.json(onDisk(part(n)), "part"));
        }
    }

    @Test
    void shortPartsStayReadable() throws IOException {
        assertTrue(onDisk(part(10)).contains("part", Tag.TAG_STRING));
    }
}
