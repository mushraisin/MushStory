package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Sleuth;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.QuestPayloads;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** Something found out: said once, kept until the story begins anew. */
final class ClueRun extends OwnRun<Sleuth.Clue> {
    /** The kind of news the client shows it as. */
    private static final int CLUE = 7;

    private boolean said;

    ClueRun(Sleuth.Clue what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (!said) MceNetwork.send(p, new QuestPayloads.Notify(CLUE, what.text(), Optional.empty()));
        said = true;
        return true;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("said", said);
    }

    @Override
    protected void load(JsonObject o) {
        said = true;
    }
}
