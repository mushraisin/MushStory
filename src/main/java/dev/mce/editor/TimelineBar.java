package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The buttons around the picture while one character is posed: tools above, what to do with the pose below. */
final class TimelineBar {
    private final TimelineScreen s;
    private UiButton play;
    private RigTools tools;

    TimelineBar(TimelineScreen s) {
        this.s = s;
    }

    void init() {
        Joints j = s.picture.joints;
        play = new BarRow("mce.editor.time.")
                .add("play", Icon.PLAY, s::togglePlay)
                .add("pose_view", Icon.CAMERA, j::view)
                .add("pose_mirror", Icon.MIRROR, j::mirror)
                .add("pose_ease", Icon.EASE, s.acts::ease)
                .add("pose_remove", Icon.TRASH, j::remove)
                .add("pose_free", Icon.NPC, j::free)
                .add("save", Icon.SAVE, s::save)
                .add("pose_done", Icon.BACK, s.acts::posed)
                .put(10, s.height - 22, s.width - 18, s::button)
                .getFirst();
        var font = Minecraft.getInstance().font;
        tools = new RigTools(j.rig, 10, 4, s.width - Help.room(font) - Veil.room(font) - 34, s::button);
    }

    void show() {
        play.icon(s.running ? Icon.PAUSE : Icon.PLAY);
        play.setMessage(Component.translatable(s.running ? "mce.editor.time.pause" : "mce.editor.time.play"));
        tools.show();
    }
}
