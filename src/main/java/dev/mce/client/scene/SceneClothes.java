package dev.mce.client.scene;

import dev.mce.client.TryLookEvent;
import dev.mce.data.model.Action;
import dev.mce.data.model.Journey;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.NpcPayloads;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.neoforged.neoforge.common.NeoForge;

/** In the editor nothing of a scene happens in the story, so a change of clothes is only shown there (D268). */
final class SceneClothes {
    private Map<String, NpcDef.Model> now = Map.of();

    /** @param scene null when nothing is shown */
    void show(ScenePlayback scene, UUID viewer) {
        Map<String, NpcDef.Model> all = new HashMap<>();
        if (scene != null && scene.instance < 0) {
            double time = scene.time(0);
            for (Track t : scene.timeline.definition().tracks())
                for (TrackKey k : t.keys())
                    if (k instanceof TrackKey.Do d && d.t() <= time)
                        for (Action a : d.actions()) if (a instanceof Journey.Dress x) put(all, x, viewer);
        }
        if (all.equals(now)) return;
        now = all;
        NeoForge.EVENT_BUS.post(new TryLookEvent(all));
    }

    private static void put(Map<String, NpcDef.Model> all, Journey.Dress d, UUID viewer) {
        String who = d.npc().map(Object::toString).orElse(NpcPayloads.WORN + viewer);
        d.model().ifPresentOrElse(m -> all.put(who, m), () -> all.remove(who));
    }
}
