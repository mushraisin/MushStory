package dev.mce.data.validate;

/**
 * One validation finding. {@code code} selects the localised label ({@code mce.validation.<code>});
 * {@code message} is an English technical detail for logs and the editor console.
 *
 * @param file display id of the file, e.g. "dialogue demo:prologue/meeting"
 * @param path field path inside the file, e.g. "nodes[3].options[1].next" (may be empty)
 */
public record Issue(Severity severity, String file, String path, String code, String message) {

    public String describe() {
        return severity + " " + file + (path.isEmpty() ? "" : " @ " + path) + " [" + code + "] " + message;
    }
}
