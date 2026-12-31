package com.kairu.core.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

public class PersistencePaths {

  public static String env = resolveEnv();

  private static String resolveEnv() {
    try (InputStream is = PersistencePaths.class.getClassLoader().getResourceAsStream("kairu.properties")) {
      if (is == null) {
        System.err.println("❌ FATAL ERROR: kairu.properties not found on the classpath!");
        System.exit(1);
      }
      Properties prop = new Properties();
      prop.load(is);
      String value = prop.getProperty("kairu.env");
      if (value == null || value.trim().isEmpty() || value.contains("${")) {
        System.err.println("❌ FATAL ERROR: Property 'kairu.env' is empty, missing or unresolved in kairu.properties! Build with -P dev or -P stable.");
        System.exit(1);
      }
      return value;
    } catch (IOException e) {
      System.err.println("❌ FATAL ERROR: Failed to read kairu.properties!");
      e.printStackTrace();
      System.exit(1);
    }
    throw new IllegalStateException("unreachable");
  }

  private static final Path HOME = Paths.get(System.getProperty("user.home"));
  private static final Path DATA_DIR = HOME.resolve(".local").resolve("share").resolve("kairu").resolve(env);
  private static final Path CONFIG_DIR = HOME.resolve(".config").resolve("kairu").resolve(env);

  public static Path dataDir() {
      return DATA_DIR;
  }

  public static Path configDir() {
      return CONFIG_DIR;
  }

  public static Path configFile() {
      return CONFIG_DIR.resolve("config");
  }

  public static Path globalConfigFile() {
      return CONFIG_DIR.resolve("global");
  }

  public static Path usersDir() {
      return usersDir(DATA_DIR);
  }

  public static Path usersDir(Path dataDir) {
      return dataDir.resolve("users");
  }

  public static Path userDir(Path dataDir, String userId) {
      return usersDir(dataDir).resolve(userId);
  }

  public static Path userDbFile(Path dataDir, String userId) {
      return userDir(dataDir, userId).resolve("kairu.db");
  }

  public static Path sessionsFile() {
        return DATA_DIR.resolve("sessions.jsonl");
  }
    
  public static Path tagFile() {
      return DATA_DIR.resolve("tags.json");
  }

}
