package dev.mce.editor;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;

/**
 * Something the author makes step by step with their own hands (D77). A step is over when what it asks for
 * is really there, so any way to do it is right.
 */
record Lesson(String name, List<Step> steps) {
    /**
     * @param button the key of the button to press, or an empty text; {@code +kind} is a line beside the map of the
     *     story, {@code ?when} a card of {@link WhenScreen}, {@code *tile} a tile of a card beside the picture
     * @param done null when the author says themselves that they are ready to go on
     */
    record Step(String words, String button, Predicate<Screen> done) {}

    static final List<Lesson> ALL = List.of(
            new Lesson(
                    "story",
                    List.of(
                            new Step("map", "@map", s -> s instanceof StoryScreen),
                            new Step("event", "+trigger", s -> s instanceof WhenScreen),
                            new Step("when", "?join", s -> s instanceof StoryScreen m && m.naming()),
                            new Step("name", "", made("", "trigger")),
                            new Step("talk", "+dialogue", made("trigger", "dialogue")),
                            new Step("quest", "+quest", made("dialogue", "quest")),
                            new Step("open", "", s -> s instanceof TalkScreen),
                            new Step(
                                    "words",
                                    "",
                                    s -> s instanceof StoryScreen
                                            || s instanceof TalkScreen g && !g.tree.changedText.isEmpty()),
                            new Step(
                                    "save",
                                    "mce.editor.save",
                                    s -> s instanceof StoryScreen || s instanceof TalkScreen g && !g.tree.dirty),
                            new Step("back", "gui.back", s -> s instanceof StoryScreen),
                            new Step("test", "mce.editor.map.play", s -> s == null))),
            new Lesson(
                    "talk",
                    List.of(
                            new Step("open", "mce.editor.home.new.dialogue", s -> naming(s) || s instanceof TalkScreen),
                            new Step("name", "mce.editor.home.make", s -> s instanceof TalkScreen),
                            new Step("words", "", talk(d -> said(d) >= 1 && !Cast.of(d.doc).isEmpty())),
                            new Step("next", "", talk(d -> said(d) >= 2 && Cast.of(d.doc).size() >= 2)),
                            new Step("pause", "mce.editor.deed.wait", holds("\"act\":\"wait\"").or(holds("\"type\":\"wait\""))),
                            new Step("look", "mce.editor.deed.look", holds("\"act\":\"look\"")),
                            new Step("pose", "mce.editor.studio.more", holds("\"act\":\"pose\"")),
                            new Step("go", "mce.editor.talk.act", holds("\"type\":\"act\"")),
                            new Step("until", "mce.editor.talk.step", holds("\"type\":\"until\"")),
                            new Step("save", "mce.editor.save", talk(d -> !d.dirty)),
                            new Step("test", "mce.editor.test", s -> s == null))),
            new Lesson(
                    "film",
                    List.of(
                            new Step("scene", "mce.editor.home.new.scene", Lesson::naming),
                            new Step("name", "mce.editor.home.make", s -> s instanceof TimelineScreen),
                            new Step("fly", "", s -> scene(s) && !has("[3.5,1.8,-2").test(s)),
                            new Step("body", "*cut.put.body", has("\"actors\":[{")),
                            new Step("place", "", null),
                            new Step("say", "*cut.do.say", s -> spoken(s) && !((TimelineScreen) s).steps.on()),
                            new Step("time", "", at(30, 95)),
                            new Step("shot", "mce.editor.cut.shot", shots(l -> l.size() > 1)),
                            new Step("second", "", shots(l -> l.size() > 1 && moved(l.get(0), l.get(1)))),
                            new Step("play", "mce.editor.time.play", Lesson::plays),
                            new Step("save", "mce.editor.time.save", Lesson::saved),
                            new Step("test", "mce.editor.time.test", s -> s == null))),
            new Lesson(
                    "steps",
                    List.of(
                            new Step("scene", "mce.editor.home.new.scene", Lesson::naming),
                            new Step("name", "mce.editor.home.make", s -> s instanceof TimelineScreen),
                            new Step(
                                    "open", "mce.editor.time.step", s -> s instanceof TimelineScreen t && t.steps.on()),
                            new Step("who", "", null),
                            new Step("say", "", Lesson::spoken),
                            new Step("go", "", null),
                            new Step("done", "", s -> s instanceof TimelineScreen t && !t.steps.on()),
                            new Step("play", "mce.editor.time.play", Lesson::plays),
                            new Step("save", "mce.editor.time.save", Lesson::saved),
                            new Step("test", "mce.editor.time.test", s -> s == null))),
            new Lesson(
                    "wounded",
                    List.of(
                            new Step("scene", "mce.editor.home.new.scene", Lesson::naming),
                            new Step("name", "mce.editor.home.make", s -> s instanceof TimelineScreen),
                            new Step("look", "", null),
                            new Step("hit", "mce.editor.cut.add", has("mce:stagger")),
                            new Step("second", "", at(15, 30)),
                            new Step("fall", "mce.editor.cut.add", has("mce:fall")),
                            new Step("third", "", at(65, 90)),
                            new Step("up", "mce.editor.cut.add", has("mce:get_up")),
                            new Step("heart", "mce.editor.cut.add", has("\"heart\"")),
                            new Step("words", "mce.editor.cut.add", Lesson::spoken),
                            new Step("walk", "mce.editor.cut.add", has("mce:limp")),
                            new Step("where", "", null),
                            new Step("play", "mce.editor.time.play", Lesson::plays),
                            new Step("save", "mce.editor.time.save", Lesson::saved),
                            new Step("test", "mce.editor.time.test", s -> s == null))),
            new Lesson(
                    "choice",
                    List.of(
                            new Step("scene", "mce.editor.home.new.scene", Lesson::naming),
                            new Step("name", "mce.editor.home.make", s -> s instanceof TimelineScreen),
                            new Step("thing", "mce.editor.cut.add", has("\"props\":[{")),
                            new Step("put", "", null),
                            new Step("ask", "mce.editor.cut.add", has("\"cursor\":true")),
                            new Step("answers", "", s -> scene(s) && Answers.written(((TimelineScreen) s).tree)),
                            new Step("hand", "", has("\"hover\"")),
                            new Step("try", "", null),
                            new Step("save", "mce.editor.time.save", Lesson::saved),
                            new Step("test", "mce.editor.time.test", s -> s == null))));

    private static boolean naming(Screen s) {
        return s instanceof HomeScreen h && h.naming() || s instanceof TimelineScreen;
    }

    private static Predicate<Screen> talk(Predicate<DocTree> is) {
        return s -> s instanceof TalkScreen t && is.test(t.tree);
    }

    private static Predicate<Screen> holds(String what) {
        return talk(d -> d.doc.toString().contains(what));
    }

    /** How many lines the author has written. */
    private static long said(DocTree d) {
        return d.changedText.stream()
                .filter(k -> k.contains(".text"))
                .map(k -> d.text.getOrDefault(k, ""))
                .filter(t -> !t.isBlank() && !t.equals("...") && !t.contains(":"))
                .count();
    }

    private static Predicate<Screen> made(String from, String kind) {
        return s -> s instanceof StoryScreen m && m.made(from, kind);
    }

    private static boolean scene(Screen s) {
        return s instanceof TimelineScreen;
    }

    private static Predicate<Screen> has(String what) {
        return s -> scene(s) && ((TimelineScreen) s).tree.doc.toString().contains(what);
    }

    private static Predicate<Screen> at(int from, int to) {
        return s -> s instanceof TimelineScreen t && !t.running && t.time >= from && t.time <= to;
    }

    private static boolean spoken(Screen s) {
        return scene(s)
                && ((TimelineScreen) s)
                        .tree.text.entrySet().stream()
                                .anyMatch(e -> e.getKey().contains("text")
                                        && !e.getValue().isBlank()
                                        && !e.getValue().equals("..."));
    }

    private static Predicate<Screen> shots(Predicate<List<Shots.Shot>> is) {
        return s -> scene(s) && is.test(Shots.of(((TimelineScreen) s).tree.doc));
    }

    /** The second shot is seen from another place than the first one. */
    private static boolean moved(Shots.Shot one, Shots.Shot other) {
        return !one.last().get("pos").equals(other.first().get("pos"))
                || !String.valueOf(one.last().get("rot")).equals(String.valueOf(other.first().get("rot")));
    }

    private static boolean plays(Screen s) {
        return s instanceof TimelineScreen t && t.running;
    }

    private static boolean saved(Screen s) {
        return scene(s) && !((TimelineScreen) s).tree.dirty;
    }
}
