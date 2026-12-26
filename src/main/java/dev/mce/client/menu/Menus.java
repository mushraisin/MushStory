package dev.mce.client.menu;

import com.google.gson.JsonObject;
import dev.mce.client.look.Looks;
import dev.mce.client.sound.ClientSounds;
import dev.mce.client.sound.StorySoundEvent;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

/** Keeps the main menu of a story, puts it where the game shows its own, and plays its music (D71). */
public final class Menus {
    /** Under this name the game asks for the music; the file is one of the look. */
    private static final ResourceLocation MUSIC =
            ResourceLocation.fromNamespaceAndPath("mce", "mce/sounds/main_menu.ogg");

    public final Looks looks;
    public final MenuPaint paint;
    private JsonObject doc = new JsonObject();
    private MenuDef menu = MenuDef.of(doc);
    private SoundInstance tune;
    private String tuned = "";

    public Menus(Looks looks) {
        this.looks = looks;
        this.paint = new MenuPaint(looks);
        paint.entrance.greet();
    }

    public void load() {
        paint.stop();
        set(looks.files.json(MenuDef.FILE));
    }

    /** Broken numbers and the like leave the menu of the game. */
    private void set(JsonObject o) {
        try {
            menu = MenuDef.of(o);
            doc = o.deepCopy();
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("MCE/Look").warn("{}: {}", MenuDef.FILE, e.toString());
        }
    }

    public JsonObject doc() {
        return doc.deepCopy();
    }

    public void save(JsonObject o) throws IOException {
        looks.files.write(MenuDef.FILE, o);
        set(o);
    }

    public void onOpening(ScreenEvent.Opening e) {
        if (e.getNewScreen() instanceof TitleScreen && menu.on()) e.setNewScreen(new MenuScreen(paint, menu));
    }

    // --- music ---

    /** Out of the world it plays in every window of the menu. */
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        boolean here = mc.level == null
                && mc.getOverlay() == null
                && menu.on()
                && !menu.music().isBlank();
        String want = here ? menu.music() : "";
        if (tune != null && (!want.equals(tuned))) {
            mc.getSoundManager().stop(tune);
            tune = null;
        }
        if (want.isEmpty() || tune != null && mc.getSoundManager().isActive(tune)) return;
        if (mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0) return;
        tuned = want;
        tune = new SimpleSoundInstance(
                MUSIC,
                SoundSource.MUSIC,
                1,
                1,
                RandomSource.create(),
                true,
                0,
                SoundInstance.Attenuation.NONE,
                0,
                0,
                0,
                true);
        mc.getSoundManager().play(tune);
    }

    public void onMusic(SelectMusicEvent e) {
        if (Minecraft.getInstance().level == null && menu.on() && !menu.music().isBlank()) e.overrideMusic(null);
    }

    public void onFind(StorySoundEvent.Find e) {
        if (!e.id().equals(MUSIC.toString())) return;
        e.found = new WeighedSoundEvents(MUSIC, null);
        e.found.addSound(
                new Sound(MUSIC, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16));
    }

    public void onOpen(StorySoundEvent.Open e) {
        if (!e.id().equals(MUSIC.toString())) return;
        String file = menu.music();
        e.stream = CompletableFuture.supplyAsync(
                () -> {
                    byte[] b = looks.files.read(file);
                    try {
                        return ClientSounds.open(b == null ? new byte[0] : b, e.looping);
                    } catch (IOException | RuntimeException x) {
                        throw new java.util.concurrent.CompletionException(x);
                    }
                },
                net.minecraft.Util.nonCriticalIoPool());
    }
}
