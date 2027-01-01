package dev.mce.client.play;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** One room of {@link HouseStage}: who lives there, and what the server says about them. */
final class HouseRoom {
    final JsonObject about;
    IsleLook look;
    HeroFigure lives, guest;
    String with = "", built = "";
    /** 0 to 1: the lamp is on; the picture is in it. */
    float lit, near;

    int x, y;

    HouseRoom(JsonObject about) {
        this.about = about;
    }

    String word(String what) {
        return about.has(what) ? about.get(what).getAsString() : "";
    }

    boolean is(String what) {
        return about.has(what) && about.get(what).getAsBoolean();
    }

    boolean open() {
        return word("state").equals("open");
    }

    List<JsonObject> list(String what) {
        List<JsonObject> out = new ArrayList<>();
        if (about.has(what)) for (JsonElement e : about.getAsJsonArray(what)) out.add(e.getAsJsonObject());
        return out;
    }

    int color() {
        return about.has("color") ? about.get("color").getAsInt() : 0xFFBE7A;
    }

    void gone() {
        if (look != null) look.close();
        if (lives != null) lives.gone();
        if (guest != null) guest.gone();
        look = null;
        lives = guest = null;
        with = built = "";
    }

    int learned() {
        return list("steps").stream().mapToInt(s -> s.get("has").getAsInt()).sum();
    }

    /** Something can be learned there, or a quest waits. */
    boolean fresh() {
        return list("steps").stream().anyMatch(s -> s.get("may").getAsString().equals("can"))
                || list("tasks").stream().anyMatch(t -> t.get("state").getAsString().equals("new"))
                || list("talks").stream().anyMatch(t -> !t.get("heard").getAsBoolean());
    }

    /** What a step gives, in words. */
    static String gives(JsonObject s) {
        StringBuilder out = new StringBuilder();
        for (JsonElement e : s.getAsJsonArray("gives")) {
            JsonObject o = e.getAsJsonObject();
            out.append(out.isEmpty() ? "" : ", ").append(GrowCard.gift(o.get("what").getAsString(), o.get("much").getAsDouble()));
        }
        return out.toString();
    }
}
