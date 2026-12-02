package com.telemune.smartai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * TelemuneSmartAi backend: every /api route (accounts, agents, templates, calls, messages, calendar, admin) plus the
 * OpenAI calls (streamed chat over SSE, TTS, transcription, summaries). Everything is stored in MySQL (database ai-agent).
 * The browser talks to voice_ai_web, which serves the pages and forwards /api/* here.
 */
@SpringBootApplication
public class SmartAiApplication {
  public static void main(String[] args) {
    // One settings file: turn an old .env + keys.env into application.properties before Spring reads it.
    String home = System.getenv().getOrDefault("APP_HOME", ".");
    String note = com.telemune.smartai.util.ConfigFile.migrate(java.nio.file.Path.of(home).toAbsolutePath().normalize());
    if (note != null) System.err.println("[settings] " + note); // run.sh keeps this in logs/error.log
    SpringApplication.run(SmartAiApplication.class, args);
  }
}
