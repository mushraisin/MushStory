package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Chat;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.Company;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Characters talk to each other; each player understands what they are near enough for (D122). */
final class ChatRun extends OwnRun<Chat> {
    /** So long they are silent after they have seen somebody, and so near one has to be for them to be looked for. */
    private static final int HUSH = 60;

    private static final double NEAR = 48;
    /** So many of the lines have to be understood. */
    private static final double MOST = 0.7;

    /** What is said now; players who listen together have the same one. */
    private static final class Talk {
        final List<NpcEntity> cast = new ArrayList<>();
        final List<ItemStack> before = new ArrayList<>();
        Company company;
        int line = -1, age, ticks, spoken, hush, way;
        boolean told;
        ServerPlayer by;
        /** Who has come into it, and for how long they have been with them. */
        ServerPlayer joiner;

        int joins;
    }

    private Talk talk = new Talk();
    private Vec3 last;
    private int seen, heard, sought;
    private float got;
    private int gotTicks;
    private boolean understood, noticed, joined, over;

    ChatRun(Chat what) {
        super(what);
    }

    @Override
    protected boolean again(Chat now) {
        return now.equals(what);
    }

    @Override
    protected Object shared() {
        return talk.cast.isEmpty() ? null : talk.cast.get(0);
    }

    @Override
    protected double claim(ServerPlayer p) {
        return !talk.cast.isEmpty() && p.level() == talk.cast.get(0).level() ? 1 : 1e6;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (what.speech().isEmpty() || joined && talk.joiner == null) return false; // it was broken off
        if (!find(p)) return true;
        last = talk.cast.get(0).position();
        if (lead instanceof ChatRun l && l.what.equals(what)) {
            talk = l.talk;
            listen(p);
            return !l.over;
        }
        if (talk.joiner != null) return with();
        if (talk.cast.stream().anyMatch(n -> n.talkingTo != null || n.directed != null || n.pair().isPresent() || n.sceneActor())) {
            silent();
            return true;
        }
        if (talk.hush > 0) {
            talk.hush--;
            silent();
            talk.company.stop();
            for (NpcEntity n : talk.cast) Company.look(n, talk.by.getEyePosition());
            listen(p);
            return true;
        }
        boolean there = switch (what.moves()) {
            case COME -> talk.company.come();
            case WALK -> talk.company.walk() || talk.company.together();
            case STAY -> true;
        };
        talk.way = talk.company.next();
        turn();
        if (there || talk.line >= 0) speak(p);
        listen(p);
        return !over;
    }

    // --- who comes into it ---

    /** @return whether this was somebody who talks here, and may be spoken to */
    boolean join(ServerPlayer p, NpcEntity n) {
        if (what.joined().isEmpty() || over || talk.joiner != null || !talk.cast.contains(n)) return false;
        joined = true;
        talk.joiner = p;
        talk.joins = 0;
        silent();
        talk.company.stop();
        Actions.run(p, what.joined(), where);
        return true;
    }

    /** They stand there and look at the player until all has been said. */
    private boolean with() {
        ServerPlayer p = talk.joiner;
        boolean here = !p.isRemoved() && p.level() == talk.cast.get(0).level();
        if (!here || ++talk.joins > 15 && !busy(p) && !MceServices.get().dialogues().inDialogue(p.getUUID())) over = true;
        else for (NpcEntity n : talk.cast) if (n.talkingTo == null && n.directed == null) Company.look(n, p.getEyePosition());
        return !over;
    }

    // --- who talks ---

    private boolean find(ServerPlayer p) {
        if (talk.cast.stream().anyMatch(NpcEntity::isRemoved)) {
            talk.cast.removeIf(NpcEntity::isRemoved);
            free();
            Talk was = talk;
            talk = new Talk();
            talk.line = was.line - (was.told ? 1 : 0); // the last line once more
            talk.way = was.way;
        }
        if (!talk.cast.isEmpty()) return true;
        if (last != null && last.distanceTo(p.position()) > NEAR || sought++ % 10 != 0 || !Guests.may(p)) return false;
        for (ResourceLocation id : what.who()) {
            int i = talk.cast.size();
            NpcEntity n = MceServices.get().npcs().find(p, id, 64).orElseGet(() -> {
                Vec3 at = last != null
                        ? last
                        : i > 0 ? talk.cast.get(0).position() : Guests.place(p, what.hear() * 0.6, 28);
                return Guests.at(p.serverLevel(), id, at.add(i * 1.5, 0, 0), p.getYRot());
            });
            MceServices.get().progress().world().leaves(n);
            n.setCompanion(true);
            n.stopAnimation();
            talk.cast.add(n);
            talk.before.add(n.getMainHandItem().copy());
        }
        talk.company = new Company(talk.cast, what.speed());
        if (what.moves() == Chat.Moves.WALK) talk.company.way(points(p, what.path(), what.anchor()), talk.way);
        return true;
    }

    private NpcEntity who(ResourceLocation id) {
        return talk.cast.get(what.who().indexOf(id));
    }

    /** Whom a line is said to: who speaks next, or has spoken before. */
    private NpcEntity to(int line) {
        ResourceLocation me = what.speech().get(line).npc();
        for (int i = line + 1; i < what.speech().size(); i++)
            if (!what.speech().get(i).npc().equals(me))
                return who(what.speech().get(i).npc());
        for (int i = line - 1; i >= 0; i--)
            if (!what.speech().get(i).npc().equals(me))
                return who(what.speech().get(i).npc());
        return null;
    }

    /** All look at the one who speaks, who looks at the one they speak to. */
    private void turn() {
        if (what.moves() == Chat.Moves.COME && talk.line < 0) return;
        int now = Math.max(0, Math.min(talk.line, what.speech().size() - 1));
        NpcEntity speaks = who(what.speech().get(now).npc()), other = to(now);
        for (NpcEntity n : talk.cast) {
            NpcEntity at = n == speaks ? other : speaks;
            if (at != null) Company.look(n, at.getEyePosition());
        }
    }

    // --- what is said ---

    private void speak(ServerPlayer p) {
        talk.age++;
        if (talk.told && talk.age == 9) gives();
        if (talk.told && talk.age < talk.ticks) return;
        if (talk.told) {
            talk.told = false;
            talk.age = 0;
            talk.spoken++; // it was said to its end
            talk.ticks = (int) (what.pause() * 20);
            return;
        }
        if (talk.age < talk.ticks) return;
        if (talk.line >= what.speech().size() - 1) {
            if (what.again()) talk.line = -1;
            else over = true;
            if (over) return;
        }
        if (!company(p)) return; // nobody is there to hear it
        talk.line++;
        tell(p);
    }

    private boolean company(ServerPlayer p) {
        double far = Math.max(20, what.hear() * 2);
        return p.serverLevel().players().stream()
                .anyMatch(x -> !x.isDeadOrDying() && talk.cast.get(0).distanceTo(x) < far);
    }

    private void tell(ServerPlayer p) {
        Chat.Line l = what.speech().get(talk.line);
        NpcEntity n = who(l.npc());
        talk.age = 0;
        talk.told = true;
        talk.ticks = l.seconds()
                .map(s -> (int) (s * 20))
                .orElse(l.say().map(Whisper::reads).orElse(40));
        JsonObject o = new JsonObject();
        o.addProperty("entity", n.getId());
        l.say().ifPresent(t -> o.addProperty("say", t));
        o.addProperty("ticks", talk.ticks);
        o.addProperty("hear", what.hear());
        o.addProperty("quiet", l.quiet());
        o.addProperty("trace", what.trace().id);
        o.addProperty("mood", l.mood().id);
        o.add("cast", Whisper.cast(talk.cast));
        if (!what.joined().isEmpty()) {
            JsonArray all = new JsonArray();
            talk.cast.forEach(x -> all.add(x.getId()));
            o.add("joins", all);
        }
        o.addProperty("anim", l.anim().map(ResourceLocation::toString).orElse(usual(l)));
        MceNetwork.near(n, new PlayPayloads.Told("chat", true, o.toString()));
    }

    private static String usual(Chat.Line l) {
        return l.item().isPresent() ? "mce:reach" : Whisper.usual(l.mood());
    }

    /** The thing goes from hand to hand. */
    private void gives() {
        what.speech().get(talk.line).item().ifPresent(id -> {
            NpcEntity to = to(talk.line),
                    from = who(what.speech().get(talk.line).npc());
            ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(id));
            if (from.getMainHandItem().is(s.getItem())) from.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            if (to != null) to.setItemSlot(EquipmentSlot.MAINHAND, s);
        });
    }

    /** The line is broken off, and is said again from its beginning. */
    private void silent() {
        if (!talk.told) return;
        talk.told = false;
        talk.line--;
        talk.age = 0;
        talk.ticks = 10;
        JsonObject o = new JsonObject();
        for (NpcEntity n : talk.cast) o.addProperty("entity", n.getId());
        o.add("cast", Whisper.cast(talk.cast));
        MceNetwork.near(
                talk.cast.get(0), new PlayPayloads.Told("chat", false, o.toString()));
    }

    // --- who listens ---

    private void listen(ServerPlayer p) {
        if (what.notice() > 0 && p.tickCount % 3 == 0 && sees(p)) {
            talk.hush = HUSH;
            talk.by = p;
            if (!noticed) Actions.run(p, what.noticed(), where);
            noticed = true;
        }
        int now = Math.clamp(talk.line, 0, what.speech().size() - 1);
        Chat.Line l = what.speech().get(now);
        if (talk.told && talk.age % 4 == 0) {
            got += Overhear.words(Overhear.far(who(l.npc()), p, l.quiet()), what.hear());
            gotTicks++;
        }
        if (seen == talk.spoken) return;
        boolean all = gotTicks > 0 && got / gotTicks >= Overhear.LINE;
        seen = talk.spoken;
        got = gotTicks = 0;
        if (now == 0) heard = 0;
        if (all) {
            heard++;
            Actions.run(p, l.does(), where);
        }
        if (now < what.speech().size() - 1
                || understood
                || heard < what.speech().size() * MOST) return;
        understood = true;
        Actions.run(p, what.heard(), where);
    }

    private boolean sees(ServerPlayer p) {
        double far = what.notice() * (p.isCrouching() ? 0.6 : 1);
        return talk.cast.stream().anyMatch(n -> HuntSenses.sees(n, p, far, 100));
    }

    @Override
    protected List<Action> over() {
        return talk.joiner != null || joined ? List.of() : what.then();
    }

    /** They are free again, or go away if they came only for this. */
    private void free() {
        for (int i = 0; i < talk.cast.size() && alone; i++) {
            NpcEntity n = talk.cast.get(i);
            if (n.isRemoved()) continue;
            n.setCompanion(false);
            n.getNavigation().stop();
            if (i < talk.before.size()) n.setItemSlot(EquipmentSlot.MAINHAND, talk.before.get(i));
            Guests.leave(n);
        }
        talk.cast.clear();
    }

    @Override
    protected void end(ServerPlayer p) {
        if (talk.cast.isEmpty()) return;
        if (alone) silent();
        if (alone) free();
        talk = new Talk();
    }

    @Override
    protected void gone() {
        end(null);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("line", talk.line);
        o.addProperty("way", talk.way);
        o.addProperty("heard", heard);
        o.addProperty("understood", understood);
        o.addProperty("noticed", noticed);
        o.addProperty("joined", joined);
        if (last != null) o.add("last", json(List.of(last)).get(0));
    }

    @Override
    protected void load(JsonObject o) {
        talk.line =
                Math.max(-1, Math.min(o.get("line").getAsInt(), what.speech().size()) - 1);
        talk.way = o.get("way").getAsInt();
        heard = o.get("heard").getAsInt();
        understood = o.get("understood").getAsBoolean();
        noticed = o.get("noticed").getAsBoolean();
        joined = o.has("joined") && o.get("joined").getAsBoolean();
        if (o.has("last")) last = vec(o.getAsJsonArray("last"));
    }
}
