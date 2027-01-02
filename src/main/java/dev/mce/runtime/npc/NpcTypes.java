package dev.mce.runtime.npc;

import dev.mce.runtime.play.Carrier;
import dev.mce.runtime.power.Shot;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers {@code mce:npc}. Registry holders are game-registry plumbing, not service state. */
public final class NpcTypes {
    private final DeferredRegister<EntityType<?>> entities;
    private final Supplier<EntityType<NpcEntity>> npc;
    private final Supplier<EntityType<Carrier>> carrier;
    private final Supplier<EntityType<Shot>> shot;

    public NpcTypes(String modId) {
        entities = DeferredRegister.create(Registries.ENTITY_TYPE, modId);
        npc = entities.register(
                "npc",
                () -> EntityType.Builder.<NpcEntity>of(NpcEntity::new, MobCategory.MISC)
                        .sized(0.6f, 1.8f)
                        .eyeHeight(1.62f)
                        .clientTrackingRange(10)
                        .build("npc"));
        carrier = entities.register(
                "carrier",
                () -> EntityType.Builder.<Carrier>of(Carrier::new, MobCategory.MISC)
                        .sized(0.5f, 0.5f)
                        .clientTrackingRange(10)
                        .updateInterval(1)
                        .noSave()
                        .noSummon()
                        .build("carrier"));
        shot = entities.register(
                "shot",
                () -> EntityType.Builder.<Shot>of(Shot::new, MobCategory.MISC)
                        .sized(0.4f, 0.4f)
                        .clientTrackingRange(12)
                        .updateInterval(20)
                        .noSave()
                        .noSummon()
                        .build("shot"));
    }

    public void register(IEventBus modBus) {
        entities.register(modBus);
        modBus.addListener(
                EntityAttributeCreationEvent.class,
                e -> e.put(
                        npc.get(),
                        NpcEntity.createMobAttributes()
                                .add(Attributes.MOVEMENT_SPEED, 0.3)
                                .add(Attributes.FLYING_SPEED, 0.5)
                                .add(Attributes.FOLLOW_RANGE, 48)
                                .add(Attributes.MAX_HEALTH, 20)
                                .build()));
    }

    public EntityType<Carrier> carrier() {
        return carrier.get();
    }

    public EntityType<Shot> shot() {
        return shot.get();
    }

    public EntityType<NpcEntity> npc() {
        return npc.get();
    }
}
