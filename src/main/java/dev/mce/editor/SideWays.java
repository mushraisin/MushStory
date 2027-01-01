package dev.mce.editor;

import net.minecraft.client.Minecraft;

/** Where the lines of the list at the side lead (D230). */
final class SideWays {
    private final EditorSession session;
    private final Runnable shuts;

    /** @param shuts puts the list away that lies over the window */
    SideWays(EditorSession session, Runnable shuts) {
        this.session = session;
        this.shuts = shuts;
    }

    static String locale() {
        return Minecraft.getInstance().options.languageCode;
    }

    void map(Side.On from) {
        shuts.run();
        if (!(from instanceof StoryScreen))
            from.go(() -> Minecraft.getInstance().setScreen(new StoryScreen(null, session, locale())));
    }

    /** Another document; "back" there leads to the map. */
    void open(Side.On from, String kind, String id) {
        shuts.run();
        if (from.here().equals(kind + " " + id)) return;
        from.go(() -> {
            StoryScreen map = new StoryScreen(null, session, locale());
            map.picked = kind + " " + id;
            Minecraft.getInstance().setScreen(map);
            session.request("open", kind, id);
        });
    }

    void make(Side.On from, String kind) {
        shuts.run();
        from.go(() -> {
            HomeScreen home = new HomeScreen(session);
            Minecraft.getInstance().setScreen(home);
            home.blank(kind);
        });
    }

    void page(Side.On from, String page) {
        shuts.run();
        if (from.here().equals(page)) return;
        from.go(() -> {
            Minecraft mc = Minecraft.getInstance();
            HomeScreen home = new HomeScreen(session);
            mc.setScreen(home);
            switch (page) {
                case "stages" -> mc.setScreen(new StagesScreen(home, session));
                case "rules" -> home.rules();
                case "theme" -> ThemeScreen.open(home, session);
                case "menu" -> mc.setScreen(new MenuEditor(home));
                case "state" -> mc.setScreen(new StateScreen(home, session));
                case "packs" -> mc.setScreen(new PacksScreen(home, session, session.story == null ? "mystory" : session.story));
                case "all" -> mc.setScreen(new BrowserScreen(session, null));
                default -> {}
            }
        });
    }
}
