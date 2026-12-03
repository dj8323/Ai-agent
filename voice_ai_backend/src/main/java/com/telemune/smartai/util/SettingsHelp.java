package com.telemune.smartai.util;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * settings-help.json (in the jar): a description, input type, choices and default for every setting the SuperAdmin can change.
 * properties = the backend application.properties, appConfig = app_config (section.key). Read once.
 */
public final class SettingsHelp {
  private static Map<String, Object> all;

  private SettingsHelp() {}

  private static synchronized Map<String, Object> all() {
    if (all == null) {
      try (InputStream in = SettingsHelp.class.getResourceAsStream("/settings-help.json")) {
        all = in == null ? Map.of() : J.obj(J.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
      } catch (Exception e) {
        all = Map.of();
      }
    }
    return all;
  }

  /** key → {help, type, choices?, default, category} for the backend application.properties. */
  public static Map<String, Object> properties() {
    Map<String, Object> out = new LinkedHashMap<>();
    J.obj(all().get("properties")).forEach((k, v) -> {
      Map<String, Object> m = new LinkedHashMap<>(J.obj(v));
      m.put("category", ConfigFile.categoryOf(k));
      out.put(k, m);
    });
    return out;
  }

  /** "section.key" → {help, type} for app_config. */
  public static Map<String, Object> appConfig() {
    return J.obj(all().get("appConfig"));
  }
}
