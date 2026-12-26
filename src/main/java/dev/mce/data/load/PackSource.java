package dev.mce.data.load;

import java.util.List;

/** Something that yields raw story files: the datapack resource manager or a folder on disk. */
public interface PackSource {
    List<RawFile> read();
}
