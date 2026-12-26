package dev.mce.client.npc;

import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Manner;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.GeoFiles;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/** A character with a 3D model that only exists in a picture of the editor (D59). */
public final class GeoDoll extends NpcEntity {
    private NpcPayloads.Entry entry;
    GeoFiles.Size size = GeoFiles.Size.USUAL;

    @SuppressWarnings("unchecked")
    public GeoDoll(ClientLevel level) {
        super(
                (EntityType<? extends NpcEntity>)
                        BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("mce", "npc")),
                level);
        wear(new NpcPayloads.Geo("", "", "", 1, false), Optional.empty());
    }

    public void wear(NpcPayloads.Geo geo, Optional<String> idle) {
        entry = new NpcPayloads.Entry(
                "",
                "",
                0,
                Optional.empty(),
                false,
                2,
                Optional.empty(),
                0,
                Optional.of(geo),
                false,
                Manner.standing(idle.map(ResourceLocation::tryParse)),
                FaceDef.USUAL,
                Optional.empty(),
                Optional.empty(),
                java.util.List.of(),
                false,
                dev.mce.data.model.Figure.USUAL,
                1,
                dev.mce.data.model.Routine.Held.NOTHING);
    }

    /** Shows one of its animations again and again, or null for standing. */
    public void show(String move) {
        if (move == null) stopAnimation();
        else playAnimation(ResourceLocation.fromNamespaceAndPath("mce", move), true, 1);
    }

    /** How big the model is; known once somebody has drawn it. */
    public GeoFiles.Size size() {
        return size;
    }

    NpcPayloads.Entry entry() {
        return entry;
    }

    @Override
    public double getTick(Object entity) {
        return Util.getMillis() / 50.0 % 1_000_000; // it stands in no world that would count for it
    }
}
