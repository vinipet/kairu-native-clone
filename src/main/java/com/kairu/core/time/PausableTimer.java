package com.kairu.core.time;

public interface PausableTimer extends Timer {
    void pause();
    void resume();
}
