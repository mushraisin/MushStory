package dev.mce.data.model;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** The characters a talk needs around the player. */
public final class Party {
    private final Set<ResourceLocation> all = new LinkedHashSet<>(), later = new HashSet<>();

    private Party(DialogueDef d) {
        d.participants().forEach(this::needs);
        for (DialogueNode n : d.nodes())
            switch (n) {
                case DialogueNode.Line l -> {
                    l.speaker().ifPresent(this::needs);
                    needs(l.to());
                    l.acts().forEach(this::acts);
                    l.instead().forEach(o -> o.acts().forEach(this::acts));
                }
                case DialogueNode.Mime m -> m.acts().forEach(this::acts);
                case DialogueNode.Until u -> u.npc().ifPresent(this::needs);
                case DialogueNode.Lead l -> needs(l.npc());
                default -> {}
            }
    }

    /** Those who are there from the beginning, in the order they come up; not those who come by themselves. */
    public static List<ResourceLocation> around(DialogueDef d) {
        return List.copyOf(new Party(d).all);
    }

    private void acts(Cue c) {
        if (c.act() == Cue.Act.COME)
            c.who().map(ResourceLocation::tryParse).filter(id -> !all.contains(id)).ifPresent(later::add);
        needs(c.who());
        needs(c.to());
    }

    private void needs(Optional<String> who) {
        who.filter(s -> s.contains(":")).map(ResourceLocation::tryParse).ifPresent(this::needs);
    }

    private void needs(ResourceLocation id) {
        if (id != null && !id.equals(DialogueNode.HERO) && !id.equals(DialogueNode.THEM) && !later.contains(id)) all.add(id);
    }
}
