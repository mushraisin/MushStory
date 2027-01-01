package dev.mce.editor;

import dev.mce.runtime.story.StorySounds;
import java.util.List;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Server answers come as {@code key:argument}; this turns them into text for the player. */
final class EditorText {
    private EditorText() {}

    static String message(String raw) {
        int colon = raw.indexOf(':');
        if (!raw.startsWith("mce.")) return raw;
        if (colon < 0) return I18n.get(raw);
        return Component.translatable(raw.substring(0, colon), raw.substring(colon + 1))
                .getString();
    }

    /** What to tell after a save; a refused one names its first problem. */
    static String result(com.google.gson.JsonObject r) {
        String text = message(r.get("message").getAsString());
        var issues = r.getAsJsonArray("issues");
        if (issues.isEmpty()) return text;
        var first = issues.get(0).getAsJsonObject();
        return "! " + text + " - " + first.get("path").getAsString() + ": "
                + first.get("message").getAsString();
    }

    /** A value from a closed list in plain words; anything else stays as it is. */
    static String value(String v) {
        int colon = v.indexOf(':');
        if (v.startsWith("actor:")) return v.substring(colon + 1);
        if (v.startsWith("anchor:")) return I18n.get("mce.editor.value.anchor", v.substring(colon + 1));
        if (StorySounds.is(v.substring(colon + 1))) return SoundPick.words(v);
        String key = "mce.editor.value." + v;
        return I18n.exists(key) ? I18n.get(key) : v;
    }

    /** An hour as a clock shows it. */
    static String clock(double hour) {
        int minutes = (int) Math.round(hour * 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    /** Under which name the words of a line are looked for: those of a panel mean something else (D236). */
    static String field(DocTree tree, DocTree.Row r) {
        if (r.key() == null) return null;
        boolean key = tree.kind.equals("panel") ? r.key().equals("key") : tree.kind.equals("trigger") && r.key().equals("of");
        if (key) return "panel_key";
        return tree.kind.equals("panel") && r.key().matches("of|side|look|way") ? "panel_" + r.key() : r.key();
    }

    /** The same word may mean different things in two fields. */
    static String value(String field, String v) {
        String key = "mce.editor.value." + field + "." + v;
        if (field != null && I18n.exists(key)) return I18n.get(key);
        if ("panel_key".equals(field)) return v.length() < 4 ? v.toUpperCase(java.util.Locale.ROOT) : v;
        if ("sign".equals(field) && v.indexOf(',') > 0) return I18n.get("mce.editor.sign.own");
        if ("look".equals(field) && I18n.exists("mce.editor.device.look." + v)) return DeviceScreen.name(v);
        String source = field == null
                ? ""
                : switch (field) {
                    case "anim", "idle", "gait", "doing", "near", "taken" -> "animation";
                    case "walk", "run", "sneak", "air", "climb", "water" -> v.indexOf(':') < 0 ? "" : "animation";
                    case "sound", "voice", "music" -> "sound";
                    case "item", "icon", "pay", "fuel" -> "item";
                    case "block", "entity", "effect" -> field;
                    case "material" -> "block";
                    default -> "";
                };
        return source.isEmpty() ? value(v) : Called.of(source, v).orElseGet(() -> value(v));
    }

    static List<Suggest.Option> named(List<Suggest.Option> all) {
        return named(null, all);
    }

    /** Options with a word of explanation for those that have none. */
    static List<Suggest.Option> named(String field, List<Suggest.Option> all) {
        return all.stream()
                .map(o -> {
                    String v = value(field, o.value());
                    if (field != null
                            && o.label().matches("[a-z_]+")
                            && !o.value().contains(":")) return new Suggest.Option(o.value(), value("type", o.label()));
                    boolean plain = o.label().isEmpty() || o.value().matches("(actor|anchor):.*");
                    return plain && !v.equals(o.value()) ? new Suggest.Option(o.value(), v) : o;
                })
                .toList();
    }

    /** A ready piece for the list, with a short explanation. */
    static Suggest.Option option(Piece piece) {
        return new Suggest.Option(
                piece.name(),
                Component.translatable("mce.editor.piece." + piece.label()).getString());
    }
}
