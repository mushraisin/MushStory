package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.mce.data.expr.Expr;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Whatever can be added has a place among the groups of "Add". */
class AddGroupsTest {
    @Test
    void nothingIsLeftWithoutAGroup() {
        for (AddGroups g : List.of(
                AddGroups.scene(), AddGroups.actions(), AddGroups.conditions(Pieces.CONDITIONS)))
            assertEquals(
                    List.of(),
                    g.groups().getOrDefault("more", List.of()).stream()
                            .map(Piece::name)
                            .toList());
    }

    @Test
    void noGroupHasAnUnknownName() {
        for (AddGroups g : List.of(AddGroups.scene(), AddGroups.actions()))
            g.groups().forEach((name, all) -> assertEquals(false, all.isEmpty(), name));
    }

    /** Whatever a condition may ask can be chosen by the author, and is said in words. */
    @Test
    void everyQuestionIsOfferedAndHasWords() throws Exception {
        String offered = Pieces.CONDITIONS.stream().map(Piece::json).reduce("", String::concat);
        var words = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                        java.nio.file.Path.of("src/main/resources/assets/mce/lang/en_us.json")))
                .getAsJsonObject();
        List<String> all = new java.util.ArrayList<>(Expr.Now.KEYS.keySet());
        all.addAll(Expr.There.KEYS.keySet());
        all.add("npc_holds");
        for (String w : Expr.Who.WORDS.split(" "))
            assertEquals(true, words.has("mce.editor.if.npc_does." + w), w);
        all.addAll(Expr.Level.PLAIN);
        all.addAll(Expr.Level.ABOUT.keySet());
        for (String fn : all) {
            assertEquals(true, offered.contains("\"" + fn + "\""), fn + " is not offered");
            String of = Expr.Now.WORDS.get(fn);
            for (String w : of == null ? new String[] {""} : of.split(" "))
                assertEquals(true, words.has("mce.editor.if." + fn + (of == null ? "" : "." + w)), fn + " " + w);
        }
        WhenFacts.ALL.values().stream().flatMap(List::stream).forEach(f -> {
            assertEquals(true, words.has("mce.editor.when.if." + f.name()), f.name());
            assertEquals(true, !WhenFacts.piece(f.name()).json().isEmpty());
        });
    }

    /** A step that never ends would hold the script for good (D215). */
    @Test
    void everyStepOfTheGameHasAnEnd() {
        List<String> endless = new java.util.ArrayList<>();
        for (List<Piece> all : AddGroups.steps().groups().values())
            for (Piece p : all) {
                if (!p.name().startsWith(AddGroups.DO) || p.name().equals("do_quest")) continue;
                String json = p.json()
                        .replace("\"@anchor\"", "\"here\"")
                        .replaceAll("(\"(?:text|title|name|say|ask|label|role)\":)\"@[^\"]+\"", "$1\"mce.story.gt.x\"")
                        .replaceAll("\"@[^\"]+\"", "\"gt:x\"");
                var a = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("do").get(0);
                var read = dev.mce.data.model.Action.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, a);
                if (read.result().map(dev.mce.runtime.story.Steps::end).orElse(null) == null)
                    endless.add(p.name() + " " + read.error().map(Object::toString).orElse(""));
            }
        org.junit.jupiter.api.Assertions.assertEquals(List.of(), endless);
    }
}
