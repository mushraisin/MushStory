package dev.mce.data.model;

import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.UnionCodec;
import net.minecraft.resources.ResourceLocation;

/** Reference to where a story or chapter starts: {"scene": id}, {"dialogue": id} or {"quest": id}. */
public sealed interface StoryRef {
    ResourceLocation id();

    record SceneRef(ResourceLocation id) implements StoryRef {}

    record DialogueRef(ResourceLocation id) implements StoryRef {}

    record QuestRef(ResourceLocation id) implements StoryRef {}

    Codec<StoryRef> CODEC = UnionCodec.<StoryRef>builder()
            .add(
                    "scene",
                    SceneRef.class,
                    RecordCodecBuilder.<SceneRef>mapCodec(
                            i -> i.group(req("scene", Primitives.ID).forGetter(SceneRef::id))
                                    .apply(i, SceneRef::new)))
            .add(
                    "dialogue",
                    DialogueRef.class,
                    RecordCodecBuilder.<DialogueRef>mapCodec(
                            i -> i.group(req("dialogue", Primitives.ID).forGetter(DialogueRef::id))
                                    .apply(i, DialogueRef::new)))
            .add(
                    "quest",
                    QuestRef.class,
                    RecordCodecBuilder.<QuestRef>mapCodec(
                            i -> i.group(req("quest", Primitives.ID).forGetter(QuestRef::id))
                                    .apply(i, QuestRef::new)))
            .build();
}
