package dev.mce.editor;

import java.util.List;
import java.util.function.Consumer;

/** Values that are picked by what they look like have a window of their own instead of a list. */
final class PickWindow {
    private PickWindow() {}

    /** @return false when the value has none */
    static boolean open(DocTree tree, DocTree.Row r, String now, Consumer<String> take) {
        String device = "look".equals(r.key()) ? Closed.device(r) : "";
        if (!device.isEmpty()) DeviceScreen.ask(device, now, take);
        else if ("sign".equals(r.key())) SignScreen.ask(now, take);
        else if (Suggest.source(tree, r).equals("style")) StyleScreen.ask(now, take);
        else {
            switch (Suggest.source(tree, r)) {
                case "item" -> ThingScreen.id(worn(r) ? List.of(ThingShelf.Tab.WEAR, ThingShelf.Tab.ITEM) : List.of(ThingShelf.Tab.ITEM), now, take);
                case "item_or_tag" -> ThingScreen.id(List.of(ThingShelf.Tab.ITEM, ThingShelf.Tab.GROUP), now, take);
                case "block" -> ThingScreen.id(List.of(ThingShelf.Tab.BLOCK), now, take);
                default -> {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean worn(DocTree.Row r) {
        return r.path().matches(".*wears\\[\\d+]");
    }
}
