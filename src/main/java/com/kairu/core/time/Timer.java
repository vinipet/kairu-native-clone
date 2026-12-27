package com.kairu.core.time;


public interface Timer {

  enum State {
    IDLE,
    RUNNING,
    PAUSED,
    STOPPED
  }

  void start();

  void stop();

  void cancel();

  State getState();
}
