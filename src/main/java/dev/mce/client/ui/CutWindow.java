package dev.mce.client.ui;

/** A window with slots that is seen only down to a line: below it the bag has the things of the player (D103). */
public interface CutWindow {
    /** @param y from the top of the window; -1: it is whole */
    void mce$cut(int y);
}
