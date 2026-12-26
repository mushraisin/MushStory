package dev.mce.data.load;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Reads {@code data/<ns>/mce/**.json} from the server's datapack resource manager. */
public final class ResourceManagerSource implements PackSource {
    private static final String ROOT = "mce";
    private final ResourceManager manager;

    public ResourceManagerSource(ResourceManager manager) {
        this.manager = manager;
    }

    @Override
    public List<RawFile> read() {
        Map<ResourceLocation, Resource> found =
                manager.listResources(ROOT, rl -> rl.getPath().endsWith(".json"));
        List<RawFile> out = new ArrayList<>();
        found.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            ResourceLocation file = e.getKey();
            String rel = file.getPath().substring(ROOT.length() + 1);
            FileKind.classify(rel).ifPresent(c -> {
                ResourceLocation id = ResourceLocation.tryBuild(file.getNamespace(), c.path());
                if (id == null) return;
                String source = e.getValue().sourcePackId() + ":data/" + file.getNamespace() + "/" + file.getPath();
                try {
                    out.add(JsonFiles.read(
                            id,
                            c.kind(),
                            RawFile.Origin.DATAPACK,
                            source,
                            e.getValue().openAsReader()));
                } catch (IOException ex) {
                    out.add(new RawFile(
                            id,
                            c.kind(),
                            RawFile.Origin.DATAPACK,
                            source,
                            Optional.empty(),
                            Optional.of("cannot read: " + ex.getMessage())));
                }
            });
        });
        return out;
    }
}
