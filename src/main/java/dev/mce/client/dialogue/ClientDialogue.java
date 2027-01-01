package dev.mce.client.dialogue;

import dev.mce.client.SightEvent;
import dev.mce.client.anim.Speakers;
import dev.mce.client.config.ClientConfig;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.VoteSign;
import dev.mce.data.model.Enums;
import dev.mce.runtime.anim.Typing;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.net.LangPayload;
import dev.mce.runtime.net.VotePayload;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.StorySounds;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client half of dialogues: opens and feeds {@link DialogueScreen}, keeps history and read lines. */
public final class ClientDialogue {
    static final int HISTORY = 200;

    /** One shown line, already resolved to text. */
    public record Entry(String speaker, int color, String text) {}

    private final StoryLocale locale;
    private final ClientConfig config;
    private final Deque<Entry> history = new ArrayDeque<>();
    private final Set<String> read = new HashSet<>();
    private final HudDialogue hud;
    /** Answers without words (D123). */
    public final HeadAnswer head = new HeadAnswer(this);

    private final HeadSigns signs = new HeadSigns(head, this);
    private final Faces faces = new Faces();
    private SoundInstance voice;
    final LetterSounds letters;
    private final Speakers speakers;
    private final TalkCamera camera;
    /** Who has said something in the talk that goes on. */
    private final Set<String> here = new HashSet<>();

    final KeyMapping continueKey;

    public ClientDialogue(
            StoryLocale locale,
            ClientConfig config,
            KeyMapping continueKey,
            Speakers speakers,
            java.util.function.BooleanSupplier scene) {
        this.camera = new TalkCamera(scene);
        this.speakers = speakers;
        this.locale = locale;
        this.config = config;
        this.letters = new LetterSounds(config);
        this.continueKey = continueKey;
        this.hud = new HudDialogue(this, continueKey);
    }

    /** Client tick, before vanilla handles keys. */
    public void tick() {
        hud.tick();
        head.tick();
        if (vote != null) vote.tick();
    }

    /** HUD layer callback. */
    public void renderHud(GuiGraphics g, DeltaTracker delta) {
        hud.render(g, delta);
        if (Minecraft.getInstance().options.hideGui) return;
        head.frame();
        signs.render(g, delta.getGameTimeDeltaPartialTick(false), g.guiHeight() - hud.above());
    }

    public TalkCamera camera() {
        return camera;
    }

    public Faces faces() {
        return faces;
    }

    public StoryLocale locale() {
        return locale;
    }

    ClientConfig config() {
        return config;
    }

    List<Entry> history() {
        return List.copyOf(history);
    }

    public void onLang(LangPayload payload) {
        locale.accept(payload);
    }

    /** A device keeps the talk that is held with it, also one that is usually shown while walking. */
    private static boolean held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen instanceof DialogueScreen && mc.screen.getClass() != DialogueScreen.class;
    }

    /** How a line comes letter by letter with its remarks. */
    Typing typing(DialoguePayloads.Line p, String text) {
        double pace = Typing.pace(p.cps(), config.typewriterSpeed(), !p.marks().isEmpty());
        return new Typing(text, pace, p.marks());
    }

    /** Said by the way: over whatever else there is, and gone again. */
    private void passing(DialoguePayloads.Line p) {
        String text = locale.text(p.textKey());
        history.addLast(new Entry(p.speakerKey().map(locale::text).orElse(""), p.speakerColor(), text));
        while (history.size() > HISTORY) history.removeFirst();
        p.speaker().ifPresent(s -> speakers.line(s, text, Enums.Mood.NEUTRAL, null));
        hud.showLine(p);
    }

    public void onLine(DialoguePayloads.Line p) {
        if (p.token() == DialoguePayloads.PASSING) {
            passing(p);
            return;
        }
        head.clear();
        vote = null;
        p.speaker().ifPresent(here::add);
        boolean seen = !read.add(p.nodeKey());
        String speaker = p.speakerKey().map(locale::text).orElse("");
        history.addLast(new Entry(speaker, p.speakerColor(), locale.text(p.textKey())));
        while (history.size() > HISTORY) history.removeFirst();
        playVoice(p.voice().map(ResourceLocation::tryParse).orElse(null));
        if (p.speaker().isEmpty()) speakers.hush();
        else
            speakers.line(
                    p.speaker().get(),
                    locale.text(p.textKey()),
                    Enums.Mood.named(p.mood()).orElse(Enums.Mood.NEUTRAL),
                    p.marks().isEmpty() ? null : typing(p, locale.text(p.textKey())));
        if (p.hud() && !held()) {
            closeScreen();
            hud.showLine(p);
        } else {
            hud.clear();
            screen().showLine(p, seen);
        }
    }

    public void onChoice(DialoguePayloads.Choice p) {
        vote = null;
        head.clear();
        boolean moves = p.options().stream().anyMatch(o -> !o.by().isEmpty());
        if (moves && (p.hud() || p.byHead()) && !held()) {
            Entry asked = history.peekLast();
            String said = p.promptKey().map(locale::text).orElse(asked == null ? "" : asked.text());
            closeScreen();
            hud.showChoice(p);
            head.begin(p, p.promptKey().isPresent() || asked == null ? "" : asked.speaker(), said);
        } else if (p.hud() && !held()) {
            closeScreen();
            hud.showChoice(p);
        } else {
            hud.clear();
            screen().showChoice(p);
        }
    }

    /** The vote on the choice that is shown (D204), or null. */
    VoteSign vote;

    public void onVote(VotePayload p) {
        vote = VoteSign.next(vote, p);
    }

    /** Somebody has done what the line waited for. */
    public void onGoOn(DialoguePayloads.GoOn p) {
        speakers.goOn(p.mark());
        hud.goOn(p);
        if (Minecraft.getInstance().screen instanceof DialogueScreen s) s.goOn(p);
    }

    public void onClose(DialoguePayloads.Close p) {
        vote = null;
        head.clear();
        here.clear();
        stopVoice();
        speakers.hush();
        hud.clear();
        camera.leave();
        closeScreen();
    }

    private static void closeScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DialogueScreen s) s.over();
    }

    void advance(int token, boolean leave) {
        PacketDistributor.sendToServer(new DialoguePayloads.Advance(token, leave));
    }

    void acted(int token, int count) {
        PacketDistributor.sendToServer(new DialoguePayloads.Acted(token, count));
    }

    void choose(int token, int index) {
        PacketDistributor.sendToServer(new DialoguePayloads.Choose(token, index));
    }

    /** Whoever talks with the player already is not offered to be talked to. */
    public void prompts(SightEvent.Prompt e) {
        if (e.who instanceof NpcEntity n
                && n.npcId().filter(id -> here.contains(id.toString())).isPresent()) e.hidden = true;
    }

    /** Disconnect: forget everything tied to the server. */
    public void reset() {
        camera.cut();
        vote = null;
        here.clear();
        stopVoice();
        faces.clear();
        hud.clear();
        head.clear();
        history.clear();
        read.clear();
        locale.clear();
    }

    private DialogueScreen screen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DialogueScreen ds) return ds;
        DialogueScreen ds = new DialogueScreen(this);
        mc.setScreen(ds);
        return ds;
    }

    private void playVoice(ResourceLocation id) {
        stopVoice();
        if (id == null) return;
        SoundEvent event =
                BuiltInRegistries.SOUND_EVENT.getOptional(id).orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
        // somebody's real voice is heard in full, a sound of the game only marks the line
        voice = SimpleSoundInstance.forUI(event, 1f, StorySounds.is(id.getPath()) ? 1f : 0.25f);
        Minecraft.getInstance().getSoundManager().play(voice);
    }

    /** A line that goes on by itself waits for its voice. */
    boolean speaking() {
        return voice != null && Minecraft.getInstance().getSoundManager().isActive(voice);
    }

    private void stopVoice() {
        if (voice != null) Minecraft.getInstance().getSoundManager().stop(voice);
        voice = null;
    }
}
