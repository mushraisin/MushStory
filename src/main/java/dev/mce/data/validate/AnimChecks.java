package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.NpcDef;
import net.minecraft.resources.ResourceLocation;

/** Body animations (D23): the files themselves and the places that play them. */
final class AnimChecks {
    private AnimChecks() {}

    static void file(Checks c, IssueSink.FileScope f, AnimDef a, KnownIds known) {
        if (a.into() >= a.length()) f.error("into", "invalid_value", "the pose begins after the end (" + a.length() + ")");
        int last = -1;
        for (int i = 0; i < a.keys().size(); i++) {
            int t = a.keys().get(i).t();
            if (t > a.length())
                f.error("keys[" + i + "].t", "invalid_value", "key is after the end (" + a.length() + ")");
            if (t <= last) f.error("keys[" + i + "].t", "invalid_value", "keys must be sorted by t, one per tick");
            last = t;
        }
        for (int i = 0; i < a.binds().size(); i++) {
            AnimDef.Bind b = a.binds().get(i);
            if (b.until().orElse(a.length()) <= b.from())
                f.error("binds[" + i + "].until", "invalid_value", "the tie ends before it starts (" + b.from() + ")");
        }
        for (int i = 0; i < a.events().size(); i++) {
            AnimDef.Event e = a.events().get(i);
            String p = "events[" + i + "]";
            if (e.t() > a.length()) f.error(p + ".t", "invalid_value", "event is after the end (" + a.length() + ")");
            e.effect().ifPresent(id -> c.effect(f, p + ".effect", id));
            e.particle()
                    .filter(id -> !known.particle(id))
                    .ifPresent(id -> f.error(p + ".particle", "dangling_ref", "unknown particle " + id));
        }
    }

    /** An animation for the player; built-in ones are absent where the mod's own data is not loaded. */
    static void player(Checks c, IssueSink.FileScope f, String path, ResourceLocation anim) {
        StoryRegistry r = c.reg;
        boolean builtIn = anim.getNamespace().equals("mce")
                && r.animations().keySet().stream()
                        .noneMatch(a -> a.getNamespace().equals("mce"));
        if (!builtIn) c.ref(f, path, "animation", r.animations(), anim);
    }

    /** A 3D model brings its own animations, often from a resource pack, which the server never sees. */
    static void npc(Checks c, IssueSink.FileScope f, String path, ResourceLocation npc, ResourceLocation anim) {
        NpcDef n = c.reg.npcs().get(npc);
        if (n != null && n.model() instanceof NpcDef.PlayerModel) player(c, f, path, anim);
    }
}
