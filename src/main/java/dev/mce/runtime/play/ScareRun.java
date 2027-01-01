package dev.mce.runtime.play;

import dev.mce.data.model.Action;
import dev.mce.data.model.Horror;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The client shows it; here is only when it is over (D95). */
final class ScareRun extends OwnRun<Horror.Scare> {
    private int age;

    ScareRun(Horror.Scare what) {
        super(what);
    }

    @Override
    protected boolean waits() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return ++age < Horror.Scare.LONG;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }
}
