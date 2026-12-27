package com.kairu.core.config;

public interface ConfigRepository {
    UserConfig find();
    void save(UserConfig config);
}
