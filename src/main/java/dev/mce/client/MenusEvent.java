package dev.mce.client;

import dev.mce.client.menu.Menus;
import net.neoforged.bus.api.Event;

/** The editor asks for the look and the main menu, which the client keeps (D70, D71). */
public final class MenusEvent extends Event {
    private Menus menus;

    public void answer(Menus menus) {
        this.menus = menus;
    }

    public Menus menus() {
        return menus;
    }
}
