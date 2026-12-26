package dev.mce.client.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class GameFileTest {
    @Test
    void theNameOfAFolderHoldsNothingAPathCouldBe() {
        assertEquals("Моя гра 2", GameFile.folder("Моя гра: 2?"));
        assertEquals("a", GameFile.folder("../a"));
        assertEquals("game", GameFile.folder("..//"));
    }

    @Test
    void onlyTheButtonsOfANewGameBeginTheWorld() {
        var menu = JsonParser.parseString("{'parts':[{'do':'quit'},{'kind':'picture'},{'do':'new_game','arg':'old'}]}")
                .getAsJsonObject();
        assertTrue(GameFile.aim(menu, "W"));
        assertEquals("W", menu.getAsJsonArray("parts").get(2).getAsJsonObject().get("arg").getAsString());
        assertFalse(menu.getAsJsonArray("parts").get(0).getAsJsonObject().has("arg"));
        assertFalse(GameFile.aim(JsonParser.parseString("{}").getAsJsonObject(), "W"));
    }
}
