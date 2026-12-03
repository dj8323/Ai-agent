package com.telemune.smartai.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The backend's one settings file: application.properties next to the jar (the backend folder), grouped by category with
 * header lines like "# ===== [Database] =====". The other place for settings is the app_config table in MySQL.
 * Spring Boot reads this file by itself (it overrides the defaults inside the jar). This class writes it in place, keeping
 * comments and categories, and turns the old .env + keys.env into it once (they are renamed *.migrated-<time>).
 */
public final class ConfigFile {
  public static final String NAME = "application.properties";

  public record Category(String name, String note, Predicate<String> match) {}

  public static final List<Category> CATEGORIES = List.of(
      new Category("Server", "Where the API listens. 127.0.0.1 = only the web app on this machine can reach it; 0.0.0.0 when the web app runs on another server (then list it in TRUSTED_PROXIES).",
          k -> k.matches("BACKEND_(PORT|HOST)|TRUSTED_PROXIES|APP_HOME")),
      new Category("Database", "MySQL 8. The database and every table are created on first start.", k -> k.startsWith("MYSQL_")),
      new Category("OpenAI", "Key from https://platform.openai.com/api-keys; optional model overrides.", k -> k.startsWith("OPENAI_")),
      new Category("Accounts & security", "The SuperAdmin is kept in the database, not here: table users, row with role_id = 0; its password is users.password "
          + "(change it in 🗃 Database). SUPERADMIN_* only to create one on the next start. "
          + "CALENDAR_TOKEN_KEY encrypts calendar sign-ins (made automatically; keep it).", k -> k.startsWith("SUPERADMIN_") || k.equals("CALENDAR_TOKEN_KEY")),
      new Category("Sign-in & OTP", "1 = on, 0 = off. A one-time code is sent on every channel that is on (WhatsApp to the account's mobile number, "
          + "email to its address); sign-in finishes when the code is typed in. test_otp_enabled=1: no code is sent, test_otp_pass is the code. "
          + "session_timeout_minutes: signed out after that many minutes without activity (0 = never). country_code_default: the country code "
          + "picked first everywhere (91 = India).",
          k -> k.startsWith("otp_") || k.startsWith("test_otp_") || k.equals("session_timeout_minutes") || k.equals("country_code_default")),
      new Category("Logging", "logs/backend.log (everything) and logs/error.log (problems). DEBUG = full detail (caller words, SQL), INFO = less.",
          k -> k.matches("LOG_LEVEL|SQL_LOG|LOG_DIR")),
      new Category("Speech: AWS", "Polly voices and Transcribe listening.", k -> k.startsWith("aws.")),
      new Category("Speech: ElevenLabs", "", k -> k.startsWith("elevenlabs.")),
      new Category("Speech: Cartesia", "", k -> k.startsWith("cartesia.")),
      new Category("Email (SMTP)", "Call summaries, emergency alerts and calendar invitations by email.", k -> k.startsWith("spring.mail.") || k.startsWith("mail.")),
      new Category("WhatsApp", "Telemune WhatsApp gateway: summaries, emergency alerts, typed messages.", k -> k.startsWith("whatsapp.")),
      new Category("Calendar", "Booking: calendar.immediate-minutes. Calendar sign-in: Google / Outlook OAuth apps and return addresses (see docs/TelemuneSmartAi-Calendar-Setup.md).",
          k -> k.startsWith("calendar.") || k.startsWith("google.oauth.") || k.startsWith("outlook.oauth.")),
      new Category("Other", "", k -> true));

  private static final Pattern HEADER = Pattern.compile("^#\\s*=+\\s*\\[(.+?)\\]\\s*=*\\s*$");
  private static final Pattern ENTRY = Pattern.compile("^\\s*([A-Za-z0-9_.\\-]+)\\s*[=:]\\s?(.*)$");
  private static final Pattern SECRET = Pattern.compile("(?i).*(pass|secret|key|token|credential|private).*");

  private ConfigFile() {}

  public static String categoryOf(String key) {
    for (Category c : CATEGORIES) if (c.match().test(key)) return c.name();
    return "Other";
  }

  /** Secret values never leave the server (shown as "set"); ports, hosts, users, regions, templates and paths are not secrets. */
  public static boolean secret(String key) {
    return SECRET.matcher(key).matches() && !key.matches("(?i).*(_PORT|_HOST|_USER|_DATABASE|region|enabled|template.*|header|params|path|url|uri|prefix|.*-id)$")
        || key.matches("(?i).*(client-secret|api-key|secret-key|access-key|password|token_key)$");
  }

  public static Map<String, String> read(Path file) throws IOException {
    Map<String, String> out = new LinkedHashMap<>();
    if (!Files.exists(file)) return out;
    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
      if (line.trim().startsWith("#") || line.trim().startsWith("!")) continue;
      Matcher m = ENTRY.matcher(line);
      if (m.matches()) out.put(m.group(1), m.group(2).trim());
    }
    return out;
  }

  /** The file as categories in file order: [{name, note, entries:[{key, value, comment}]}]. Entries before any header go to "Other". */
  public static List<Map<String, Object>> sections(Path file) throws IOException {
    Map<String, Map<String, Object>> byName = new LinkedHashMap<>();
    String current = "Other", comment = "";
    if (Files.exists(file)) {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        String t = line.trim();
        Matcher h = HEADER.matcher(t);
        if (h.matches()) { current = h.group(1).trim(); comment = ""; continue; }
        if (t.isEmpty()) { comment = ""; continue; }
        if (t.startsWith("#")) {
          String c = t.replaceFirst("^#+\\s?", "");
          if (comment.isEmpty() && c.equals(section(byName, current).get("note"))) continue; // the category's own note line
          comment = comment.isEmpty() ? c : comment + "\n" + c;
          continue;
        }
        Matcher m = ENTRY.matcher(line);
        if (!m.matches()) { comment = ""; continue; }
        @SuppressWarnings("unchecked") List<Map<String, Object>> entries = (List<Map<String, Object>>) section(byName, current).get("entries");
        entries.add(J.map("key", m.group(1), "value", m.group(2).trim(), "comment", comment));
        comment = "";
      }
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> sec : byName.values()) if (!((List<?>) sec.get("entries")).isEmpty()) out.add(sec);
    return out;
  }

  private static Map<String, Object> section(Map<String, Map<String, Object>> byName, String name) {
    return byName.computeIfAbsent(name, n -> {
      String note = CATEGORIES.stream().filter(c -> c.name().equals(n)).map(Category::note).findFirst().orElse("");
      return J.map("name", n, "note", note, "entries", new ArrayList<Map<String, Object>>());
    });
  }

  private static int rank(String category) {
    for (int i = 0; i < CATEGORIES.size(); i++) if (CATEGORIES.get(i).name().equals(category)) return i;
    return CATEGORIES.size() - 1;
  }

  /** Drop category headers left with no settings (only their note / blank lines) after a removal. */
  private static List<String> dropEmpty(List<String> lines) {
    List<String> out = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      if (HEADER.matcher(lines.get(i).trim()).matches()) {
        int j = i + 1;
        boolean any = false;
        for (; j < lines.size() && !HEADER.matcher(lines.get(j).trim()).matches(); j++) if (ENTRY.matcher(lines.get(j)).matches() && !lines.get(j).trim().startsWith("#")) any = true;
        if (!any) { i = j - 1; continue; }
      }
      out.add(lines.get(i));
    }
    return out;
  }

  private static String header(String name) {
    return "# ===== [" + name + "] =====";
  }

  /** Changes keys in place, removes keys, and adds new keys at the end of their category (made if missing). Keeps a backup. */
  public static synchronized void update(Path file, Map<String, String> changes, Set<String> remove, Path backupDir) throws IOException {
    List<String> lines = Files.exists(file) ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8)) : new ArrayList<>();
    if (Files.exists(file) && backupDir != null) {
      Files.createDirectories(backupDir);
      Files.copy(file, backupDir.resolve(NAME + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))), StandardCopyOption.REPLACE_EXISTING);
    }
    Map<String, String> left = new LinkedHashMap<>(changes);
    List<String> out = new ArrayList<>();
    for (String line : lines) {
      Matcher m = line.trim().startsWith("#") ? null : ENTRY.matcher(line);
      if (m != null && m.matches()) {
        String key = m.group(1);
        if (remove != null && remove.contains(key)) continue;
        if (left.containsKey(key)) { out.add(key + "=" + clean(left.remove(key))); continue; }
      }
      out.add(line);
    }
    for (Map.Entry<String, String> e : left.entrySet()) insert(out, categoryOf(e.getKey()), e.getKey() + "=" + clean(e.getValue()));
    Files.write(file, (String.join("\n", remove == null || remove.isEmpty() ? out : dropEmpty(out)).replaceAll("\n{3,}", "\n\n").replaceAll("\n+$", "") + "\n").getBytes(StandardCharsets.UTF_8));
    try { file.toFile().setReadable(false, false); file.toFile().setReadable(true, true); file.toFile().setWritable(false, false); file.toFile().setWritable(true, true); }
    catch (Exception ignored) { /* best effort: owner only */ }
  }

  private static String clean(String v) {
    return v == null ? "" : v.replace("\r", "").replace("\n", " ").trim();
  }

  /** Put a line at the end of its category's block (before the next header), or add the category at the end. */
  private static void insert(List<String> out, String category, String line) {
    int start = -1;
    for (int i = 0; i < out.size(); i++) {
      Matcher h = HEADER.matcher(out.get(i).trim());
      if (h.matches() && h.group(1).trim().equals(category)) { start = i; break; }
    }
    if (start < 0) { // new category: before the first header that comes later in CATEGORIES (else at the end)
      int rank = rank(category), at = out.size();
      for (int i = 0; i < out.size(); i++) {
        Matcher h = HEADER.matcher(out.get(i).trim());
        if (h.matches() && rank(h.group(1).trim()) > rank) { at = i; break; }
      }
      List<String> block = new ArrayList<>(List.of(header(category)));
      String note = CATEGORIES.get(rank).note();
      if (!note.isEmpty()) block.add("# " + note);
      block.add(line);
      block.add("");
      if (at == out.size() && !out.isEmpty() && !out.get(out.size() - 1).isBlank()) block.add(0, "");
      out.addAll(at, block);
      return;
    }
    int end = out.size();
    for (int i = start + 1; i < out.size(); i++) if (HEADER.matcher(out.get(i).trim()).matches()) { end = i; break; }
    while (end > start + 1 && out.get(end - 1).isBlank()) end--;
    out.add(end, line);
  }

  /** A new file with every given entry under its category (in the CATEGORIES order), each with its comment line. */
  public static String render(List<String[]> entries) {
    StringBuilder sb = new StringBuilder("# TelemuneSmartAi backend settings. The other place for settings is the app_config table (SuperAdmin → Server).\n"
        + "# The SuperAdmin can change this file in the app (SuperAdmin → Server) and restart the backend from there.\n");
    for (Category c : CATEGORIES) {
      List<String[]> mine = entries.stream().filter(e -> categoryOf(e[0]).equals(c.name())).toList();
      if (mine.isEmpty()) continue;
      sb.append("\n").append(header(c.name())).append("\n");
      if (!c.note().isEmpty()) sb.append("# ").append(c.note()).append("\n");
      for (String[] e : mine) {
        if (e.length > 2 && e[2] != null && !e[2].isBlank()) for (String c2 : e[2].split("\n")) sb.append("# ").append(c2).append("\n");
        sb.append(e[0]).append("=").append(e[1]).append("\n");
      }
    }
    return sb.toString();
  }

  /**
   * Once: when application.properties is missing but the old .env and/or keys.env are there, build it from them (keys.env
   * values win, like before) and rename the old files to *.migrated-<time>. Returns a short note, or null if nothing to do.
   */
  public static String migrate(Path home) {
    try {
      Path props = home.resolve(NAME), env = home.resolve(".env"), keys = home.resolve("keys.env");
      if (Files.exists(props) || (!Files.exists(env) && !Files.exists(keys))) return null;
      Map<String, String[]> all = new LinkedHashMap<>();
      for (Path f : List.of(env, keys)) {
        if (!Files.exists(f)) continue;
        StringBuilder comment = new StringBuilder();
        for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
          String t = line.trim();
          if (t.isEmpty()) { comment.setLength(0); continue; }
          if (t.matches("^#\\s*-{3,}.*")) { comment.setLength(0); continue; } // old "# ---- Name ----" headers
          if (t.startsWith("#")) { comment.append(comment.length() > 0 ? "\n" : "").append(t.replaceFirst("^#\\s?", "")); continue; }
          Matcher m = ENTRY.matcher(line);
          if (!m.matches()) { comment.setLength(0); continue; }
          all.put(m.group(1), new String[]{m.group(1), m.group(2).trim(), comment.toString()});
          comment.setLength(0);
        }
      }
      Files.writeString(props, render(new ArrayList<>(all.values())), StandardCharsets.UTF_8);
      try { props.toFile().setReadable(false, false); props.toFile().setReadable(true, true); } catch (Exception ignored) { /* best effort */ }
      String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
      for (Path f : List.of(env, keys)) if (Files.exists(f)) Files.move(f, f.resolveSibling(f.getFileName() + ".migrated-" + stamp));
      return "Moved " + all.size() + " settings from .env/keys.env into " + NAME + " (old files kept as *.migrated-" + stamp + ")";
    } catch (Exception e) {
      return "Couldn't build " + NAME + " from .env/keys.env: " + e.getMessage();
    }
  }
}
