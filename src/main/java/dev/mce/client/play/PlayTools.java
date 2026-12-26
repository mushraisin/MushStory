package dev.mce.client.play;

import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Speakers;
import dev.mce.client.dialogue.ClientDialogue;
import dev.mce.client.dialogue.TalkCamera;
import dev.mce.client.light.StoryLights;
import dev.mce.client.npc.Statues;
import dev.mce.client.scene.StoryPicture;
import dev.mce.client.ui.Projection;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.world.phys.Vec3;

/**
 * What the views of {@link PlayView} use of the rest of the client.
 *
 * @param belt the player wants the belt of the story at the bottom of the screen
 * @param goal where the story leads the player now
 * @param taken so much of the top of the screen a boss and the news take now
 * @param style puts a style of the windows on; null takes it off
 */
public record PlayTools(
        UnaryOperator<String> text,
        Speakers speakers,
        TalkCamera camera,
        StoryPicture picture,
        Projection screen,
        Consumer<String> style,
        ClientAnims anims,
        StoryLights lights,
        BooleanSupplier belt,
        BooleanSupplier sky,
        BooleanSupplier lamps,
        ClientDialogue talks,
        Supplier<Optional<Vec3>> goal,
        IntSupplier taken,
        Statues statues) {}
