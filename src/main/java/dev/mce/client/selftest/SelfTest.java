package dev.mce.client.selftest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.client.config.ClientConfig;
import dev.mce.client.ui.Mods;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.ClientHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Scripted in-game check for development (M8): runs a plain text script once the player is in a
 * world, takes screenshots and writes what commands answered into a report. Started only when
 * the {@code mce.selftest} system property names a script (see the {@code clientSelfTest} run).
 *
 * <p>Script lines: {@code wait <ticks>}, {@code cmd <command>} (run as op by the player),
 * {@code shot <name>}, {@code press <key mapping name>}, {@code key <glfw key name>}, {@code click <x> <y>},
 * {@code type <text>}, {@code screen}, {@code close}, {@code hud on|off},
 * {@code state} (scene and tick), {@code signal}/{@code await <name>} and {@code rejoin} (two players),
 * {@code config <name> <value>} (a client setting), {@code note <text>}, {@code quit}. Empty lines and lines starting with {@code #} are skipped.
 */

public final class SelfTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/SelfTest");

    private final List<String> lines;
    private final Path out;
    private final ClientConfig config;
    private final PrintWriter report;
    private final Edges edges = new Edges();
    private int line;
    private int wait = 60;
    /** Keys kept down and for how many ticks more. */
    private final java.util.Map<InputConstants.Key, Integer> held = new java.util.HashMap<>();

    private String until;
    private final Settle settle = new Settle();
    private int patience;
    private String tapKey;
    private int taps;
    private int tapWait; // let the world settle first
    private boolean done, quiet;
    /** The script has gone to the main menu. */
    private boolean left;
    /** Folder the clients of a two-player test share; null in single player. */
    private final Path sync;

    private final Supplier<String> state;
    private Path barrier;
    private final Ears ears = new Ears();
    private final Frames frames = new Frames();
    private final Twitch twitch = new Twitch();

    private SelfTest(List<String> lines, Path out, ClientConfig config, Supplier<String> state) throws IOException {
        String shared = System.getProperty("mce.selftest.sync");
        this.sync = shared == null ? null : Path.of(shared);
        this.state = () -> state.get() + " window " + window();
        this.lines = lines;
        this.config = config;
        this.out = out;
        Files.createDirectories(out);
        this.report = new PrintWriter(Files.newBufferedWriter(out.resolve("report.txt"), StandardCharsets.UTF_8), true);
    }

    private static String window() {
        var s = Minecraft.getInstance().screen;
        return s == null ? "none" : s.getClass().getSimpleName();
    }

    /** Null unless {@code -Dmce.selftest=<script>} is set and readable. */
    public static SelfTest fromSystemProperty(Path gameDir, ClientConfig config, Supplier<String> state) {
        String script = System.getProperty("mce.selftest");
        if (script == null || script.isBlank()) return null;
        try {
            Path file = Path.of(script);
            // MCE_SELFTEST=<name> picks another script next to the default one
            String pick = System.getenv("MCE_SELFTEST");
            if (pick != null && !pick.isBlank()) file = file.resolveSibling(pick + ".txt");
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            Path out = gameDir.resolve("selftest")
                    .resolve(file.getFileName().toString().replaceAll("\\.[^.]*$", ""));
            LOGGER.info("Self-test {} ({} lines), output in {}", file, lines.size(), out);
            return new SelfTest(lines, out, config, state);
        } catch (IOException e) {
            LOGGER.error("Cannot read self-test script {}", script, e);
            return null;
        }
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (done || !left && (mc.player == null || mc.level == null)) return;
        if (!left && mc.getSingleplayerServer() == null && sync == null) return; // never on somebody's server
        if (quiet) mc.getToasts().clear();
        if (barrier != null) {
            if (!Files.exists(barrier)) return;
            barrier = null;
        }
        mc.options.pauseOnLostFocus = false;
        if (quiet) mc.gui.getChat().clearMessages(false);
        held.replaceAll((key, left) -> left - 1);
        held.forEach((key, left) -> KeyMapping.set(key, left > 0));
        held.values().removeIf(left -> left <= 0);
        if (taps > 0 && --tapWait <= 0) {
            key(mc, tapKey);
            tapWait = 3;
            taps--;
        }
        if (until != null) {
            if (!state.get().contains(until) && --patience > 0) return;
            if (patience <= 0) report.println("  ! never came: " + until + "; " + state.get());
            until = null;
        }
        if (settle.waits(mc)) return;
        if (Pointer.hauls(mc.screen)) return;
        if (line == 0 && mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return; // a busy computer
        if (wait > 0) {
            wait--;
            return;
        }
        while (line < lines.size() && wait == 0 && !settle.on() && until == null && barrier == null && !done && !Pointer.hauling()) {
            String raw = lines.get(line++).strip();
            if (raw.isEmpty() || raw.startsWith("#")) continue;
            report.println("> " + raw);
            run(mc, raw);
        }
        if (line >= lines.size() && wait == 0 && barrier == null && !done) finish(mc);
    }

    /** Takes "shift" and "ctrl" off the start and holds them for the next step. */
    private static String held(String arg) {
        for (String k : new String[] {"shift", "ctrl"}) {
            System.setProperty(Mods.HELD + k, String.valueOf(arg.startsWith(k + " ")));
            if (arg.startsWith(k + " ")) arg = arg.substring(k.length() + 1);
        }
        return arg;
    }

    /** From x y, to x y; before them "shift", "ctrl" and "right" for the right button. */
    private void drag(Minecraft mc, String arg) {
        arg = Pointer.named(held(arg), state.get());
        Pointer.drag(mc, arg);
        held("");
    }

    private void run(Minecraft mc, String raw) {
        int space = raw.indexOf(' ');
        String op = space < 0 ? raw : raw.substring(0, space);
        String arg = space < 0 ? "" : raw.substring(space + 1).strip();
        switch (op) {
            case "wait" -> wait = Integer.parseInt(arg);
            case "cmd" -> command(mc, arg.startsWith("/") ? arg.substring(1) : arg);
            case "shot" -> {
                // a minimised window has no picture, and clicks land nowhere
                if (mc.getMainRenderTarget().width <= 1) {
                    report.println("  ! the game window is minimised, no picture for " + arg);
                    return;
                }
                String name = arg + ".png";
                // saved as <out>/screenshots/<name>
                Screenshot.grab(out.toFile(), name, mc.getMainRenderTarget(), c -> {});
                report.println("  saved screenshots/" + name + ", " + edges.seen() + " words and frames");
                edges.wrong().forEach(w -> report.println("  ! " + arg + ": " + w));
            }
            case "quiet" -> quiet = true; // no answers of commands and no news of the game in the pictures
            case "open" -> // kind and id of a document, while the editor is open
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new dev.mce.client.SideEvent(arg));
            case "press" -> press(mc, arg);
            case "key" -> key(mc, arg);
            case "hold" -> hold(mc, arg.split(" "));
            case "settle" -> settle.begin(mc);
            case "until" -> { // the state says this, or 20 seconds are over
                until = arg;
                patience = 400;
            }
            case "tap" -> { // a key again and again: tap space 10
                tapKey = arg.split(" ")[0];
                taps = Integer.parseInt(arg.split(" ")[1]);
            }
            case "click" -> {
                String[] xy = arg.split(" ");
                if (mc.screen != null)
                    Pointer.press(mc.screen, Double.parseDouble(xy[0]), Double.parseDouble(xy[1]), 0);
                if (mc.screen != null) mc.screen.mouseReleased(Double.parseDouble(xy[0]), Double.parseDouble(xy[1]), 0);
            }
            case "button" -> { // by its translation key, wherever it stands
                if (mc.screen != null && !Pointer.found(mc.screen, arg) && !Pointer.page(arg)) report.println("  no button " + arg);
            }
            case "mouse" -> { // the cursor goes there
                String[] xy = arg.split(" ");
                double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
                double scale = mc.getWindow().getGuiScale();
                // what hovering reads; the real cursor of the computer stays where it is
                ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, mc.mouseHandler, x * scale, "xpos");
                ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, mc.mouseHandler, y * scale, "ypos");
                if (mc.screen != null) mc.screen.mouseMoved(x, y);
            }
            case "down", "up" -> { // the left button stays down until "up"
                String[] xy = arg.split(" ");
                double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
                if (mc.screen != null && op.equals("down")) Pointer.press(mc.screen, x, y, 0);
                else if (mc.screen != null) mc.screen.mouseReleased(x, y, 0);
            }
            case "fly", "lift", "right" -> Pointer.more(mc.screen, op, arg);
            case "drag" -> drag(mc, arg);
            case "haul" -> Pointer.haul(mc.screen, arg); // from x y, to x y, in so many ticks; held until "up"
            case "draw" -> Pointer.draw(mc, arg);
            case "scroll" -> { // x y notches
                String[] v = held(arg).split(" ");
                double by = Double.parseDouble(v[2]);
                if (mc.screen != null)
                    mc.screen.mouseScrolled(Double.parseDouble(v[0]), Double.parseDouble(v[1]), 0, by);
                else net.neoforged.neoforge.client.ClientHooks.onMouseScroll(mc.mouseHandler, 0, by);
                held("");
            }
            case "type" -> {
                if (mc.screen != null) arg.chars().forEach(ch -> mc.screen.charTyped((char) ch, 0));
            }
            case "drop" -> { // a file next to the script, as if pulled into the window
                Path here = Path.of(System.getProperty("mce.selftest")); // several with | between them
                if (mc.screen != null)
                    mc.screen.onFilesDrop(java.util.Arrays.stream(arg.split("\\|"))
                            .map(here::resolveSibling)
                            .toList());
            }
            case "screen" ->
                report.println("  screen: " + window());
            case "view" -> // first, third (from behind) or front
                mc.options.setCameraType(
                        switch (arg) {
                            case "third" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                            case "front" -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                            default -> net.minecraft.client.CameraType.FIRST_PERSON;
                        });
            case "title" -> mc.setScreen(
                    arg.equals("sounds")
                            ? new net.minecraft.client.gui.screens.options.SoundOptionsScreen(null, mc.options)
                            : new TitleScreen());
            case "leave" -> { // to the main menu; the script goes on there and in the next world
                left = true;
                mc.level.disconnect();
                mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.empty()));
                mc.setScreen(new TitleScreen());
                wait = 20;
            }
            case "close" -> mc.setScreen(null);
            case "pause" -> mc.pauseGame(false);
            case "hud" -> mc.options.hideGui = arg.equals("off");
            case "size" -> { // of the window; a full HD screen has 480x270 units, as "size 960 540" does
                String[] wh = arg.split(" ");
                mc.getWindow().setWindowed(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
            }
            case "config" -> {
                String[] nv = arg.split(" ");
                if (!config.override(nv[0], nv[1])) report.println("  ! unknown setting " + nv[0]);
            }
            case "state" -> report.println("  state " + System.currentTimeMillis() + " " + state.get());
            case "signal" -> {
                try {
                    Files.createDirectories(sync);
                    Files.createFile(sync.resolve(arg));
                } catch (IOException e) {
                    report.println("  ! cannot signal " + arg + ": " + e);
                }
            }
            case "await" -> barrier = sync.resolve(arg);
            case "rejoin" -> Rejoin.now(mc);
            case "world" -> mc.createWorldOpenFlows().openWorld("mce_selftest", () -> {}); // after "leave"
            case "sounds" -> { // "sounds begin", then "sounds" tells what is heard
                if (arg.startsWith("music ")) ears.music(mc, Double.parseDouble(arg.substring(6)));
                else if (arg.startsWith("of ")) report.println("  heard: " + ears.of(arg.substring(3)));
                else if (arg.equals("begin")) mc.getSoundManager().addListener(ears);
                else report.println("  heard: " + ears.now(mc));
            }
            case "note" -> report.println("  " + arg);
            case "frames", "twitch" -> { // "frames begin", then "frames" tells how it went; the same for "twitch"
                boolean f = op.equals("frames");
                if (!arg.equals("begin")) report.println("  " + arg + ": " + (f ? frames.end() : twitch.end()));
                else if (f) frames.begin();
                else twitch.begin();
            }
            case "quit" -> finish(mc);
            default -> report.println("  ! unknown step: " + op);
        }
    }

    private void command(Minecraft mc, String command) {
        if (mc.getSingleplayerServer() == null) {
            mc.player.connection.sendCommand(command); // answers are in the client log
            return;
        }
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        List<String> answers = new ArrayList<>();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p == null) return;
            CommandSource capture = new CommandSource() {
                @Override
                public void sendSystemMessage(Component message) {
                    synchronized (answers) {
                        answers.add(message.getString());
                    }
                    p.sendSystemMessage(message);
                }

                @Override
                public boolean acceptsSuccess() {
                    return true;
                }

                @Override
                public boolean acceptsFailure() {
                    return true;
                }

                @Override
                public boolean shouldInformAdmins() {
                    return false;
                }
            };
            server.getCommands()
                    .performPrefixedCommand(
                            p.createCommandSourceStack().withPermission(4).withSource(capture), command);
            synchronized (answers) {
                answers.forEach(a -> report.println("  = " + a));
            }
        });
    }

    private void press(Minecraft mc, String name) {
        for (KeyMapping k : mc.options.keyMappings) {
            if (k.getName().equals(name)) {
                InputConstants.Key key = k.getKey();
                KeyMapping.click(key);
                return;
            }
        }
        report.println("  ! no key mapping " + name);
    }

    /** A key by GLFW name (r, 1, escape, enter...): to the open screen, or as a key mapping press. */
    private void key(Minecraft mc, String name) {
        int mods = 0;
        if (name.startsWith("ctrl+")) {
            mods = org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL;
            name = name.substring(5);
        }
        InputConstants.Key key;
        try {
            key = InputConstants.getKey("key.keyboard." + name);
        } catch (IllegalArgumentException e) {
            key = InputConstants.UNKNOWN;
        }
        if (key == InputConstants.UNKNOWN) {
            report.println("  ! unknown key " + name);
            return;
        }
        if (mc.screen != null) {
            Screen s = mc.screen; // the same way a real key goes
            if (!ClientHooks.onScreenKeyPressedPre(s, key.getValue(), 0, mods)) s.keyPressed(key.getValue(), 0, mods);
        } else {
            KeyMapping.click(key);
        }
    }

    /** Keeps a key down while the script goes on: {@code hold w 40}. */
    private void hold(Minecraft mc, String[] what) {
        if (what[0].equals("{duel}")) what[0] = state.get().replaceAll("(?s).*key=(\\w+).*", "$1");
        InputConstants.Key key =
                InputConstants.getKey((what[0].startsWith("mouse.") ? "key." : "key.keyboard.") + what[0]);
        held.put(key, Integer.parseInt(what[1]));
        KeyMapping.set(key, true);
    }

    private void finish(Minecraft mc) {
        done = true;
        report.println("done");
        report.close();
        LOGGER.info("Self-test finished, output in {}", out);
        mc.stop();
    }
}
