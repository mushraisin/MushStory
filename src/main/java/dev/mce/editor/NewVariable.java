package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.resources.language.I18n;

/** A variable made where it is needed (D54): the author types a name nobody has, and it exists. */
final class NewVariable {
    private static final Pattern COMPARED = Pattern.compile("(.*args)\\[(\\d+)]\\.id");
    private static final String FROM = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюяыэёъ";
    private static final String[] TO = {
        "a", "b", "v", "h", "g", "d", "e", "ye", "zh", "z", "y", "i", "yi", "y", "k", "l", "m", "n", "o", "p", "r", "s",
        "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "yu", "ya", "y", "e", "yo", ""
    };

    private NewVariable() {}

    /** While the author types, the last line of the list offers to make what was typed. */
    static void offer(SuggestBox box, String ns) {
        box.make(typed -> {
            String id = id(typed, ns);
            return id == null ? null : new Suggest.Option(FormEdit.NEW + id, I18n.get("mce.editor.new_variable", id));
        });
    }

    /** The id for what was typed, or null when nothing of it can be one. Words of any language will do. */
    static String id(String typed, String ns) {
        String s = typed.strip().toLowerCase(Locale.ROOT);
        String story = ns;
        int colon = s.indexOf(':');
        if (colon >= 0) {
            story = s.substring(0, colon);
            s = s.substring(colon + 1);
        }
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            int i = FROM.indexOf(c);
            if (i >= 0) out.append(TO[i]);
            else if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_') out.append(c);
            else if (c == ' ' || c == '-') out.append('_');
        }
        String name = out.toString().replaceAll("^_+|_+$", "");
        return name.isEmpty() || !story.matches("[a-z0-9_.-]+") ? null : story + ":" + name;
    }

    /** Takes a choice from the list: makes the variable when it was the offer. Returns its id. */
    static String take(String value, String type, Suggest.Known known) {
        if (!value.startsWith(FormEdit.NEW)) return value;
        String id = value.substring(FormEdit.NEW.length());
        if (id.contains(":")) known.declare(id, type);
        else known.anchor(id); // only places have no story before their name
        return id;
    }

    /** What type a variable has to be at this line: that of the value it gets or is compared with. */
    static String type(DocTree tree, DocTree.Row r) {
        if ("into".equals(r.key())) return "string";
        Matcher m = COMPARED.matcher(r.path());
        if (m.matches()) {
            DocTree.Row other = Form.row(tree, m.group(1) + "[" + (m.group(2).equals("0") ? 1 : 0) + "]");
            return of(other == null ? null : other.value());
        }
        JsonObject o =
                r.parent() != null && r.parent().isJsonObject() ? r.parent().getAsJsonObject() : new JsonObject();
        return of(o.get("value"));
    }

    private static String of(JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) return "bool";
        var p = value.getAsJsonPrimitive();
        if (p.isBoolean()) return "bool";
        if (p.isString()) return "string";
        return p.getAsDouble() == Math.rint(p.getAsDouble()) && !p.getAsString().contains(".") ? "int" : "float";
    }
}
