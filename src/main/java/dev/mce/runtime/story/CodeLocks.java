package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Journey;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Code locks that wait for an answer (D42), one for a player. The client never learns the code. */
public final class CodeLocks {
    private static final class Open {
        final int token;
        final Action.Code lock;
        final String where;
        /** The variable that keeps what is written, when any word is right. */
        final ResourceLocation into;
        int left;

        Open(int token, Action.Code lock, String where, ResourceLocation into) {
            this.into = into;
            this.token = token;
            this.lock = lock;
            this.where = where;
            this.left = lock.tries() == 0 ? -1 : lock.tries();
        }
    }

    private final Map<UUID, Open> open = new HashMap<>();
    private int nextToken = 1;

    public void ask(ServerPlayer p, Action.Code lock, String where) {
        Open o = new Open(nextToken++, lock, where, null);
        open.put(p.getUUID(), o);
        String answer = lock.answer().strip();
        String signs = signs(answer);
        MceNetwork.send(p, new KitPayloads.Lock(o.token, lock.text(), answer.length(), signs, look(lock, signs)));
    }

    /** Any word will do: no signs are named. */
    void ask(ServerPlayer p, Journey.Word w, String where) {
        var typed = Optional.of(Enums.LockLook.TYPEWRITER);
        Open o = new Open(
                nextToken++, new Action.Code(w.text(), "", 0, typed, w.then(), List.of()), where, w.into());
        open.put(p.getUUID(), o);
        MceNetwork.send(p, new KitPayloads.Lock(o.token, w.text(), w.longest(), "", Enums.LockLook.TYPEWRITER));
    }

    /** As a name is written: a capital letter first. */
    static String name(String typed) {
        String s = typed.strip().replaceAll("\\s+", " ").replaceAll("[|{}]", "");
        if (s.length() > 32) s = s.substring(0, 32);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            boolean first = i == 0 || " -".indexOf(s.charAt(i - 1)) >= 0;
            out.append(first ? Character.toUpperCase(s.charAt(i)) : Character.toLowerCase(s.charAt(i)));
        }
        return out.toString();
    }

    private static final String DIGITS = "0123456789", LATIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String UKRAINIAN = "АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯ";
    /** So many rings still fit on a padlock, so many wires on an abacus. */
    private static final int RINGS = 12, WIRES = 6;

    /** The alphabets the answer is written with, and what else is in it. */
    static String signs(String answer) {
        String upper = answer.strip().toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (String set : List.of(DIGITS, UKRAINIAN, LATIN))
            if (upper.chars().anyMatch(c -> set.indexOf(c) >= 0)) out.append(set);
        upper.chars()
                .filter(c -> out.indexOf(String.valueOf((char) c)) < 0)
                .distinct()
                .sorted()
                .forEach(c -> out.append((char) c));
        return out.toString();
    }

    /** What the author chose, as long as the answer can be entered with it. */
    static Enums.LockLook look(Action.Code lock, String signs) {
        int n = lock.answer().strip().length();
        Enums.LockLook look = lock.look().orElse(Enums.LockLook.RINGS);
        if (look == Enums.LockLook.ABACUS && (!signs.equals(DIGITS) || n > WIRES)) look = Enums.LockLook.RINGS;
        return look == Enums.LockLook.RINGS && n > RINGS ? Enums.LockLook.TYPEWRITER : look;
    }

    public void onTry(ServerPlayer p, KitPayloads.LockTry t) {
        Open o = open.get(p.getUUID());
        if (o == null || o.token != t.token()) return;
        String word = o.into == null ? "" : name(t.answer());
        boolean right = o.into == null ? same(o.lock.answer(), t.answer()) : !word.isEmpty();
        if (o.into != null && right)
            MceServices.get().variables().set(o.into, p.getUUID(), new Value.Str(word));
        if (!right && o.left > 0) o.left--;
        if (right || o.left == 0) open.remove(p.getUUID());
        MceNetwork.send(p, new KitPayloads.LockResult(o.token, right, o.left));
        Actions.run(p, right ? o.lock.right() : o.lock.wrong(), o.where);
    }

    // --- a thing to look at closely (D66) ---

    private record Shown(int token, Action.Examine what, String where, Set<Integer> found) {}

    private final Map<UUID, Shown> shown = new HashMap<>();

    void show(ServerPlayer p, Action.Examine e, String where) {
        Item item = BuiltInRegistries.ITEM.getOptional(e.item()).orElse(Items.BARRIER);
        Shown s = new Shown(nextToken++, e, where, new HashSet<>());
        shown.put(p.getUUID(), s);
        var hidden = e.all().stream()
                .map(d -> new KitPayloads.Hidden(d.side(), d.text()))
                .toList();
        MceNetwork.send(p, new KitPayloads.Examine(s.token, new ItemStack(item), e.text(), hidden));
    }

    /** The player has noticed something; each counts once, and the last one ends it. */
    public void onExamined(ServerPlayer p, KitPayloads.Examined found) {
        Shown s = shown.get(p.getUUID());
        if (s == null || s.token != found.token()) return;
        var all = s.what.all();
        if (found.detail() < 0 || found.detail() >= all.size() || !s.found.add(found.detail())) return;
        Actions.run(p, all.get(found.detail()).actions(), s.where);
        if (s.found.size() < all.size()) return;
        shown.remove(p.getUUID(), s); // an action may have shown the next thing
        Actions.run(p, s.what.found(), s.where);
    }

    /** Case and spaces around do not matter. */
    static boolean same(String a, String b) {
        return a.strip().toLowerCase(Locale.ROOT).equals(b.strip().toLowerCase(Locale.ROOT));
    }

    public void forget(ServerPlayer p) {
        open.remove(p.getUUID());
        shown.remove(p.getUUID());
    }

    public void clear() {
        open.clear();
        shown.clear();
    }
}
