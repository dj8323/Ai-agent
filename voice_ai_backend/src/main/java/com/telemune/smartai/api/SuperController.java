package com.telemune.smartai.api;

import com.telemune.smartai.service.AuthService;
import com.telemune.smartai.service.LogService;
import com.telemune.smartai.util.ConfigFile;
import com.telemune.smartai.util.J;
import com.telemune.smartai.web.ApiException;
import com.telemune.smartai.web.Ctx;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.jdbc.support.rowset.SqlRowSetMetaData;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * SuperAdmin only (ApiFilter answers 404 to everyone else):
 * - /server-config: the backend's one settings file, application.properties, by category. Secret values never leave the
 *   server ({set: true}); they are replaced only when a new value is typed. Every save keeps a copy in config-backups/.
 * - /logs: the backend's logs (backend.log, error.log, restart.log), read from a byte offset so the page can follow them live.
 * - /db/*: the MySQL database: tables, browse/edit/add/delete rows by primary key, and run one SQL statement.
 * - /restart: run ./run.sh in the background (it stops this copy and starts a new one with the new settings).
 */
@RestController
@RequestMapping("/api/super")
public class SuperController {
  private static final Logger log = LoggerFactory.getLogger(SuperController.class);
  private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9_.\\-]{1,100}$");
  private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{1,64}$");
  private static final List<String> LOGS = List.of("backend.log", "error.log", "restart.log");
  private static final int MAX_ROWS = 500;

  private final Path home;
  private final Path logDir;
  private final LogService logs;
  private final JdbcTemplate jdbc;
  private final Environment env;

  public SuperController(@Value("${app.home}") String home, LogService logs, DataSource ds, Environment env) {
    this.home = Path.of(home).toAbsolutePath().normalize();
    this.logDir = this.home.resolve(env.getProperty("LOG_DIR", "logs")).normalize();
    this.logs = logs;
    this.env = env;
    this.jdbc = new JdbcTemplate(ds);
    this.jdbc.setMaxRows(MAX_ROWS);
    this.jdbc.setQueryTimeout(60);
  }

  private Path file() {
    return home.resolve(ConfigFile.NAME);
  }

  // ---------- settings file ----------

  /** {file, home, sections:[{name, note, entries:[{key, secret, value | set, comment, env}]}], categories}. */
  @GetMapping("/server-config")
  Map<String, Object> read() throws IOException {
    List<Map<String, Object>> sections = ConfigFile.sections(file());
    for (Map<String, Object> s : sections) {
      for (Object o : (List<?>) s.get("entries")) {
        @SuppressWarnings("unchecked") Map<String, Object> e = (Map<String, Object>) o;
        String key = (String) e.get("key"), value = (String) e.get("value");
        boolean secret = ConfigFile.secret(key);
        e.put("secret", secret);
        if (secret) { e.remove("value"); e.put("set", !value.isEmpty()); }
        if (System.getenv(key) != null) e.put("env", true); // an environment variable wins over this line
      }
    }
    return J.map("file", "voice_ai_backend/" + ConfigFile.NAME, "home", home.toString(), "exists", Files.exists(file()), "sections", sections,
        "categories", ConfigFile.CATEGORIES.stream().map(ConfigFile.Category::name).toList(),
        "notes", ConfigFile.CATEGORIES.stream().collect(java.util.stream.Collectors.toMap(ConfigFile.Category::name, ConfigFile.Category::note, (a, b) -> a, LinkedHashMap::new)),
        "known", com.telemune.smartai.util.SettingsHelp.properties()); // every setting with its help, type and default (also the ones not in the file)
  }

  /** Body {changes:{KEY: value}, remove:[KEY]}: written in place (comments and categories kept; new keys go to their category). */
  @PutMapping("/server-config")
  Map<String, Object> write(@RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) throws IOException {
    Map<String, String> changes = new LinkedHashMap<>();
    J.obj(body.get("changes")).forEach((k, v) -> changes.put(k, v == null ? "" : String.valueOf(v)));
    Set<String> remove = new HashSet<>();
    if (body.get("remove") instanceof List<?> l) for (Object o : l) remove.add(String.valueOf(o));
    if (changes.isEmpty() && remove.isEmpty()) return J.map("ok", true, "changed", List.of());
    for (String k : changes.keySet()) {
      if (!KEY.matcher(k).matches()) throw ApiException.bad("Bad setting name: " + k);
      if (changes.get(k).matches("(?s).*[\\r\\n].*")) throw ApiException.bad("Values can't contain line breaks (" + k + ").");
    }
    for (String k : remove) if (!KEY.matcher(k).matches()) throw ApiException.bad("Bad setting name: " + k);
    if (changes.containsKey("test_otp_pass") && !com.telemune.smartai.service.SignInService.sixDigits(changes.get("test_otp_pass").trim()))
      throw ApiException.bad("test_otp_pass must be 6 digits (numbers only).");
    ConfigFile.update(file(), changes, remove, home.resolve("config-backups"));
    List<String> names = new ArrayList<>(changes.keySet());
    remove.forEach(r -> names.add("-" + r));
    log.info("Settings ({}) changed by {}: {}", ConfigFile.NAME, ctx.username(), names); // names only, never values
    logs.activity(ctx, "server.config", ConfigFile.NAME, J.map("keys", names));
    return J.map("ok", true, "changed", names, "restartNeeded", true);
  }

  // ---------- logs ----------

  /** ?file=backend.log&from=<byte offset>: what was added since `from` (or the last ~200 KB), with the new size. */
  @GetMapping("/logs")
  Map<String, Object> logs(@RequestParam(defaultValue = "backend.log") String file, @RequestParam(defaultValue = "-1") long from) throws IOException {
    if (!LOGS.contains(file)) throw ApiException.bad("Unknown log.");
    Path p = logDir.resolve(file);
    if (!Files.exists(p)) return J.map("file", file, "files", LOGS, "size", 0, "from", 0, "text", "");
    long size = Files.size(p), max = 200_000;
    long start = from >= 0 && from <= size ? from : Math.max(0, size - max);
    if (size - start > max) start = size - max;
    byte[] buf = new byte[(int) (size - start)];
    try (RandomAccessFile f = new RandomAccessFile(p.toFile(), "r")) { f.seek(start); f.readFully(buf); }
    return J.map("file", file, "files", LOGS, "size", size, "from", start, "text", new String(buf, StandardCharsets.UTF_8));
  }

  // ---------- restart ----------

  /**
   * Restarts the backend: starts ./run.sh in the background (it stops this copy, rebuilds if the code changed, and starts a
   * fresh one with the new settings), then answers. The web app keeps running; the page waits for /api/health.
   */
  @PostMapping("/restart")
  ResponseEntity<Map<String, Object>> restart(@RequestAttribute("ctx") Ctx ctx) throws IOException {
    File run = home.resolve("run.sh").toFile();
    if (!run.canExecute()) throw ApiException.bad("run.sh wasn't found next to the backend, so it can't restart itself. Restart it from its terminal.");
    Files.createDirectories(logDir);
    logs.activity(ctx, "server.restart", "backend", null);
    log.warn("Restart requested by {}", ctx.username());
    new ProcessBuilder("/bin/bash", "-c", "sleep 1; exec nohup ./run.sh")
        .directory(home.toFile())
        .redirectOutput(ProcessBuilder.Redirect.appendTo(logDir.resolve("restart.log").toFile()))
        .redirectErrorStream(true)
        .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")))
        .start();
    return ResponseEntity.accepted().body(J.map("ok", true, "message", "Restarting. The backend is back in about 10–20 seconds."));
  }

  // ---------- database ----------

  private String schema() {
    return jdbc.queryForObject("SELECT DATABASE()", String.class);
  }

  /** Tables of this database with row counts (exact up to 100 000 rows, else MySQL's estimate) and sizes. */
  @GetMapping("/db/tables")
  Map<String, Object> tables() {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> t : jdbc.queryForList("SELECT TABLE_NAME n, TABLE_ROWS r, DATA_LENGTH + INDEX_LENGTH b FROM information_schema.TABLES "
        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE' ORDER BY TABLE_NAME")) {
      String n = (String) t.get("n");
      long est = t.get("r") == null ? 0 : ((Number) t.get("r")).longValue();
      long rows = est > 100_000 ? est : jdbc.queryForObject("SELECT COUNT(*) FROM `" + n + "`", Long.class);
      out.add(J.map("name", n, "rows", rows, "estimate", est > 100_000, "bytes", t.get("b")));
    }
    return J.map("database", schema(), "tables", out);
  }

  /** Columns of a table (validated against information_schema, so names are safe to put in SQL). */
  private List<Map<String, Object>> columns(String table) {
    if (table == null || !NAME.matcher(table).matches()) throw ApiException.bad("Bad table name.");
    List<Map<String, Object>> cols = jdbc.queryForList("SELECT COLUMN_NAME name, COLUMN_TYPE type, IS_NULLABLE = 'YES' nullable, COLUMN_KEY k, "
        + "COLUMN_DEFAULT def, EXTRA extra FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? ORDER BY ORDINAL_POSITION", table);
    if (cols.isEmpty()) throw ApiException.notFound("No such table.");
    for (Map<String, Object> c : cols) {
      c.put("nullable", J.bool(c.get("nullable")));
      c.put("primary", "PRI".equals(c.remove("k")));
      c.put("auto", String.valueOf(c.get("extra")).contains("auto_increment"));
    }
    return cols;
  }

  private static Object cell(Object v) {
    if (v == null || v instanceof Number || v instanceof Boolean || v instanceof String) return v;
    if (v instanceof byte[] b) return "<" + b.length + " bytes>";
    return String.valueOf(v);
  }

  /** ?page&size&q (text search in every column)&sort&dir: one page of rows plus the columns and the total. */
  @GetMapping("/db/table/{table}")
  Map<String, Object> browse(@PathVariable String table, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "50") int size,
                             @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String sort, @RequestParam(defaultValue = "desc") String dir) {
    List<Map<String, Object>> cols = columns(table);
    List<String> names = cols.stream().map(c -> (String) c.get("name")).toList();
    size = Math.max(1, Math.min(size, 200));
    page = Math.max(1, page);
    String where = "";
    List<Object> args = new ArrayList<>();
    if (!q.isBlank()) {
      where = " WHERE " + String.join(" OR ", names.stream().map(n -> "CAST(`" + n + "` AS CHAR) LIKE ?").toList());
      for (String ignored : names) args.add("%" + q.trim() + "%");
    }
    String order = names.contains(sort) ? sort : cols.stream().filter(c -> J.bool(c.get("primary"))).map(c -> (String) c.get("name")).findFirst()
        .orElse(names.contains("created_at") ? "created_at" : names.get(0));
    long total = jdbc.queryForObject("SELECT COUNT(*) FROM `" + table + "`" + where, Long.class, args.toArray());
    args.add(size);
    args.add((page - 1) * size);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM `" + table + "`" + where + " ORDER BY `" + order + "` " + ("asc".equalsIgnoreCase(dir) ? "ASC" : "DESC")
        + " LIMIT ? OFFSET ?", args.toArray())) {
      Map<String, Object> row = new LinkedHashMap<>();
      r.forEach((k, v) -> row.put(k, cell(v)));
      rows.add(row);
    }
    return J.map("table", table, "columns", cols, "primaryKey", cols.stream().filter(c -> J.bool(c.get("primary"))).map(c -> c.get("name")).toList(),
        "rows", rows, "total", total, "page", page, "size", size, "sort", order, "dir", "asc".equalsIgnoreCase(dir) ? "asc" : "desc");
  }

  /**
   * users: a new password typed into password or password_hash (plain text) sets both columns, the real password and its hash.
   */
  private static Map<String, Object> pairPassword(String table, Map<String, Object> m) {
    if (!"users".equals(table)) return m;
    Map<String, Object> out = new LinkedHashMap<>(m);
    Object plain = m.get("password"), hash = m.get("password_hash");
    if (plain != null && !String.valueOf(plain).isEmpty()) out.put("password_hash", AuthService.hashPassword(String.valueOf(plain)));
    else if (hash != null && !String.valueOf(hash).isEmpty() && !String.valueOf(hash).startsWith("scrypt$")) {
      String p = String.valueOf(hash);
      out.put("password", p.startsWith("plain:") ? p.substring(6) : p);
    }
    return out;
  }

  /** users.password_hash typed as a plain password here is stored hashed (scrypt) at once. */
  private static Object stored(String table, String col, Object v) {
    if ("users".equals(table) && "password_hash".equals(col) && v != null && !String.valueOf(v).isEmpty() && !String.valueOf(v).startsWith("scrypt$")) {
      String plain = String.valueOf(v);
      return AuthService.hashPassword(plain.startsWith("plain:") ? plain.substring(6) : plain);
    }
    return v instanceof Map || v instanceof List ? J.json(v) : v;
  }

  private String keyWhere(String table, List<Map<String, Object>> cols, Map<String, Object> key, List<Object> args) {
    List<String> pk = cols.stream().filter(c -> J.bool(c.get("primary"))).map(c -> (String) c.get("name")).toList();
    if (pk.isEmpty()) throw ApiException.bad(table + " has no primary key: change it with SQL instead.");
    for (String k : pk) {
      if (!key.containsKey(k)) throw ApiException.bad("Missing key column " + k + ".");
      args.add(key.get(k));
    }
    return " WHERE " + String.join(" AND ", pk.stream().map(k -> "`" + k + "` = ?").toList()) + " LIMIT 1";
  }

  private void checkCols(List<Map<String, Object>> cols, Set<String> wanted) {
    Set<String> have = new HashSet<>();
    cols.forEach(c -> have.add((String) c.get("name")));
    for (String w : wanted) if (!have.contains(w)) throw ApiException.bad("No column " + w + ".");
  }

  /** Body {key:{pk: value}, changes:{column: value}}. */
  @PutMapping("/db/table/{table}/row")
  Map<String, Object> updateRow(@PathVariable String table, @RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    List<Map<String, Object>> cols = columns(table);
    Map<String, Object> changes = pairPassword(table, J.obj(body.get("changes")));
    if (changes.isEmpty()) return J.map("ok", true, "affected", 0);
    checkCols(cols, changes.keySet());
    List<Object> args = new ArrayList<>();
    List<String> sets = new ArrayList<>();
    changes.forEach((k, v) -> { sets.add("`" + k + "` = ?"); args.add(stored(table, k, v)); });
    String sql = "UPDATE `" + table + "` SET " + String.join(", ", sets) + keyWhere(table, cols, J.obj(body.get("key")), args);
    int n = jdbc.update(sql, args.toArray());
    log.info("DB console: {} updated {} row(s) in {} ({})", ctx.username(), n, table, changes.keySet());
    logs.activity(ctx, "db.update", table, J.map("key", body.get("key"), "columns", changes.keySet(), "affected", n));
    return J.map("ok", true, "affected", n);
  }

  /** Body {values:{column: value}}. */
  @PostMapping("/db/table/{table}/row")
  Map<String, Object> insertRow(@PathVariable String table, @RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    List<Map<String, Object>> cols = columns(table);
    Map<String, Object> values = pairPassword(table, J.obj(body.get("values")));
    if (values.isEmpty()) throw ApiException.bad("Nothing to add.");
    checkCols(cols, values.keySet());
    List<Object> args = new ArrayList<>();
    values.forEach((k, v) -> args.add(stored(table, k, v)));
    String sql = "INSERT INTO `" + table + "` (" + String.join(", ", values.keySet().stream().map(k -> "`" + k + "`").toList()) + ") VALUES ("
        + String.join(", ", values.keySet().stream().map(k -> "?").toList()) + ")";
    int n = jdbc.update(sql, args.toArray());
    log.info("DB console: {} added a row to {}", ctx.username(), table);
    logs.activity(ctx, "db.insert", table, J.map("columns", values.keySet()));
    return J.map("ok", true, "affected", n);
  }

  /** Body {key:{pk: value}}. */
  @DeleteMapping("/db/table/{table}/row")
  Map<String, Object> deleteRow(@PathVariable String table, @RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    List<Map<String, Object>> cols = columns(table);
    List<Object> args = new ArrayList<>();
    int n = jdbc.update("DELETE FROM `" + table + "`" + keyWhere(table, cols, J.obj(body.get("key")), args), args.toArray());
    log.info("DB console: {} deleted {} row(s) from {}", ctx.username(), n, table);
    logs.activity(ctx, "db.delete", table, J.map("key", body.get("key"), "affected", n));
    return J.map("ok", true, "affected", n);
  }

  /** Text without comments and quoted parts, to look at the statement's shape. */
  private static String shape(String sql) {
    return sql.replaceAll("'(?:[^'\\\\]|\\\\.|'')*'", "''").replaceAll("\"(?:[^\"\\\\]|\\\\.)*\"", "\"\"").replaceAll("`[^`]*`", "``")
        .replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)(--\\s|#).*$", " ")
        .trim().replaceAll("\\s+", " ");
  }

  /** Why a statement needs a second "yes", or null. */
  static String risky(String s) {
    String u = s.toUpperCase(Locale.ROOT);
    if (u.matches("^(DROP|TRUNCATE|ALTER|RENAME|GRANT|REVOKE)\\b.*")) return "It changes or removes a table or permissions.";
    if (u.matches("^(CREATE|DROP|ALTER) USER\\b.*")) return "It changes MySQL accounts.";
    if (u.matches("^(DELETE|UPDATE)\\b.*") && !u.matches(".*\\bWHERE\\b.*")) return "It has no WHERE, so it changes every row.";
    return null;
  }

  /** Body {sql, confirm}: one statement. Reads return up to 500 rows; changes return the number of rows changed. */
  @PostMapping("/db/sql")
  ResponseEntity<Map<String, Object>> sql(@RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    String sql = J.str(body.get("sql")).trim().replaceAll(";\\s*$", "");
    if (sql.isEmpty()) throw ApiException.bad("Type a SQL statement.");
    String s = shape(sql);
    if (s.contains(";")) throw ApiException.bad("One statement at a time.");
    String first = s.split("[\\s(]", 2)[0].toUpperCase(Locale.ROOT);
    String why = risky(s);
    if (why != null && !J.bool(body.get("confirm"))) return ResponseEntity.status(409).body(J.map("needsConfirm", true, "reason", why));
    long t0 = System.nanoTime();
    Map<String, Object> audit = J.map("statement", s.length() > 500 ? s.substring(0, 500) + "…" : s); // quoted values hidden
    try {
      if (List.of("SELECT", "SHOW", "DESCRIBE", "DESC", "EXPLAIN", "WITH", "TABLE", "VALUES").contains(first)) {
        SqlRowSet rs = jdbc.queryForRowSet(sql);
        SqlRowSetMetaData md = rs.getMetaData();
        List<String> cols = new ArrayList<>();
        for (int i = 1; i <= md.getColumnCount(); i++) cols.add(md.getColumnLabel(i));
        List<List<Object>> rows = new ArrayList<>();
        while (rs.next()) {
          List<Object> row = new ArrayList<>();
          for (int i = 1; i <= cols.size(); i++) row.add(cell(rs.getObject(i)));
          rows.add(row);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        log.info("DB console: {} ran {} ({} rows, {} ms)", ctx.username(), first, rows.size(), ms);
        logs.activity(ctx, "db.sql", first, J.map("statement", audit.get("statement"), "rows", rows.size()));
        return ResponseEntity.ok(J.map("kind", "rows", "columns", cols, "rows", rows, "limited", rows.size() >= MAX_ROWS, "ms", ms));
      }
      int n = jdbc.update(sql);
      long ms = (System.nanoTime() - t0) / 1_000_000;
      log.warn("DB console: {} ran {} ({} rows changed, {} ms)", ctx.username(), first, n, ms);
      logs.activity(ctx, "db.sql", first, J.map("statement", audit.get("statement"), "affected", n));
      return ResponseEntity.ok(J.map("kind", "update", "affected", n, "ms", ms));
    } catch (org.springframework.dao.DataAccessException e) {
      Throwable root = e.getMostSpecificCause();
      log.info("DB console: {} statement failed: {}", ctx.username(), root.getMessage());
      throw ApiException.bad(root.getMessage());
    }
  }

  /** Who runs the database (for the page's header). */
  @GetMapping("/db/info")
  Map<String, Object> info() {
    return J.map("database", schema(), "version", jdbc.queryForObject("SELECT VERSION()", String.class),
        "host", env.getProperty("MYSQL_HOST", "localhost") + ":" + env.getProperty("MYSQL_PORT", "3306"), "user", env.getProperty("MYSQL_USER", "root"));
  }
}
