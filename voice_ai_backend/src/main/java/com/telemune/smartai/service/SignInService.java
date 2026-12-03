package com.telemune.smartai.service;

import com.telemune.smartai.db.Db;
import com.telemune.smartai.util.J;
import com.telemune.smartai.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Sign-in settings from the backend application.properties ([Sign-in & OTP]) and the one-time sign-in codes:
 *   otp_enabled_wp / otp_enabled_sms / otp_enabled_mail = 1: a code goes out on that channel after the password is right;
 *   test_otp_enabled = 1: nothing is sent and test_otp_pass is the code (the channels are not checked);
 *   otp_valid_minutes (5), session_timeout_minutes (5: signed out after that long without activity, 0 = never),
 *   country_code_default (91: the country code picked first on every page).
 * Codes are 6 digits. They live in login_otps (otp = the code, readable on the owner's request; code_hash is what is checked), 5 tries per code, a new code at most every 30 seconds.
 */
@Service
public class SignInService {
  private static final Logger log = LoggerFactory.getLogger(SignInService.class);
  private static final SecureRandom RNG = new SecureRandom();
  private static final int MAX_TRIES = 5;
  private static final int RESEND_SECONDS = 30;

  private final Db db;
  private final NotifyService notify;
  private final Environment env;

  public SignInService(Db db, NotifyService notify, Environment env) {
    this.db = db;
    this.notify = notify;
    this.env = env;
  }

  private String prop(String k, String def) {
    String v = env.getProperty(k);
    return v == null || v.isBlank() ? def : v.trim();
  }

  private boolean on(String k) {
    String v = prop(k, "0");
    return "1".equals(v) || "true".equalsIgnoreCase(v) || "on".equalsIgnoreCase(v) || "yes".equalsIgnoreCase(v);
  }

  private int num(String k, int def) {
    try { return Integer.parseInt(prop(k, String.valueOf(def))); } catch (NumberFormatException e) { return def; }
  }

  public boolean testMode() { return on("test_otp_enabled"); }

  /** Channels that are on: whatsapp, sms, email. */
  public List<String> channels() {
    List<String> c = new ArrayList<>();
    if (on("otp_enabled_wp")) c.add("whatsapp");
    if (on("otp_enabled_sms")) c.add("sms");
    if (on("otp_enabled_mail")) c.add("email");
    return c;
  }

  public boolean required() { return testMode() || !channels().isEmpty(); }

  public int validMinutes() { return Math.max(1, num("otp_valid_minutes", 5)); }

  /** Minutes without activity before a session ends (0 = never). */
  public int sessionTimeoutMinutes() { return Math.max(0, num("session_timeout_minutes", 5)); }

  /** The dialling code picked first on every page, digits only (91). */
  public String countryCodeDefault() {
    String v = prop("country_code_default", "91").replaceAll("[^\\d]", "");
    return v.isEmpty() ? "91" : v;
  }

  /** What the pages need (sign-in page and the app). */
  public Map<String, Object> publicSettings() {
    return J.map("otp", required(), "otpTest", testMode(), "otpChannels", testMode() ? List.of() : channels(), "otpDigits", 6,
        "sessionTimeoutMinutes", sessionTimeoutMinutes(), "countryCodeDefault", countryCodeDefault());
  }

  private static String sha(String t) {
    try {
      return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Codes are always 6 digits (000000–999999). */
  public static boolean sixDigits(String c) { return c != null && c.matches("\\d{6}"); }

  private String newCode() {
    if (testMode()) {
      String t = prop("test_otp_pass", "123456");
      if (sixDigits(t)) return t;
      log.warn("test_otp_pass must be 6 digits; using 123456");
      return "123456";
    }
    return String.format("%06d", RNG.nextInt(1_000_000));
  }

  private static String maskNumber(String cc, String n) {
    String d = n == null ? "" : n;
    return "+" + cc + " " + (d.length() <= 4 ? d : "•".repeat(d.length() - 4) + d.substring(d.length() - 4));
  }

  private static String maskEmail(String e) {
    int at = e.indexOf('@');
    return at <= 1 ? e : e.charAt(0) + "•".repeat(Math.min(6, at - 1)) + e.substring(at);
  }

  /** Sends the code on every channel that is on. Returns where it went; throws when nothing could be sent. */
  private List<String> send(Map<String, Object> u, String code) {
    List<String> sent = new ArrayList<>();
    if (testMode()) { sent.add("Test mode: use the test code"); return sent; }
    List<String> problems = new ArrayList<>();
    String name = J.str(u.get("name")), cc = J.str(u.get("country_code")), msisdn = J.str(u.get("msisdn")), email = J.str(u.get("email"));
    int minutes = validMinutes();
    for (String ch : channels()) {
      switch (ch) {
        case "whatsapp" -> {
          if (msisdn.isEmpty() || cc.isEmpty()) { problems.add("WhatsApp: there is no mobile number on this account"); continue; }
          Map<String, Object> r = notify.sendOtpWhatsApp(cc + msisdn, name, code, minutes);
          if (Boolean.TRUE.equals(r.get("ok"))) sent.add("WhatsApp " + maskNumber(cc, msisdn));
          else problems.add("WhatsApp: " + J.str(r.get("error"), 160));
        }
        case "email" -> {
          if (email.isEmpty()) { problems.add("email: there is no email address on this account"); continue; }
          Map<String, Object> r = notify.sendOtpEmail(email, name, code, minutes);
          if (Boolean.TRUE.equals(r.get("ok"))) sent.add("email " + maskEmail(email));
          else problems.add("email: " + J.str(r.get("error"), 160));
        }
        case "sms" -> problems.add("SMS: sending codes by SMS is not set up on the server yet");
        default -> { }
      }
    }
    log.info("Sign-in code for {}: sent to {}{}", u.get("username"), sent.isEmpty() ? "nowhere" : String.join(", ", sent),
        problems.isEmpty() ? "" : " (not sent: " + String.join("; ", problems) + ")");
    if (sent.isEmpty()) throw new ApiException(503, "We couldn't send your sign-in code (" + String.join("; ", problems) + "). Ask your admin.");
    return sent;
  }

  /** After the right password (or a new sign-up): a code goes out, and the page gets a challenge token to send back with it. */
  public Map<String, Object> start(Map<String, Object> u, boolean remember, String ip, String purpose) {
    String code = newCode();
    List<String> sent = send(u, code);
    byte[] raw = new byte[32];
    RNG.nextBytes(raw);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    db.exec("DELETE FROM login_otps WHERE expires_at < UTC_TIMESTAMP(3) OR user_id = ?", u.get("id")); // one waiting code per account
    db.exec("INSERT INTO login_otps (token_hash, user_id, code_hash, otp, purpose, remember, sent_to, ip, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        sha(token), u.get("id"), sha(token + ":" + code), code, purpose, remember ? 1 : 0, J.str(String.join(", ", sent), 200), J.str(ip, 64),
        J.utc(Instant.now().plusSeconds(validMinutes() * 60L)));
    return answer(token, sent);
  }

  private Map<String, Object> answer(String token, List<String> sent) {
    return J.map("ok", true, "otp", true, "challenge", token, "sentTo", sent, "test", testMode(),
        "expiresInSeconds", validMinutes() * 60, "resendInSeconds", RESEND_SECONDS, "digits", 6);
  }

  /** The result of typing a code. ok → user (users row), remember, purpose; else status + error (+ userId for the sign-in log). */
  public record Check(boolean ok, Map<String, Object> user, boolean remember, String purpose, int status, String error) {}

  public Check verify(String challenge, String code) {
    Map<String, Object> row = challenge == null || challenge.isBlank() ? null
        : db.one("SELECT o.*, u.username FROM login_otps o JOIN users u ON u.id = o.user_id WHERE o.token_hash = ?", sha(challenge));
    if (row == null) return new Check(false, null, false, null, 400, "This code has expired. Sign in again.");
    Map<String, Object> user = db.one("SELECT id, username, name, role_id, disabled, deleted_at FROM users WHERE id = ?", row.get("user_id"));
    if (J.num(db.one("SELECT (expires_at < UTC_TIMESTAMP(3)) AS gone FROM login_otps WHERE token_hash = ?", sha(challenge)).get("gone")) == 1) {
      db.exec("DELETE FROM login_otps WHERE token_hash = ?", sha(challenge));
      return new Check(false, user, false, null, 400, "This code has expired. Sign in again.");
    }
    String typed = code == null ? "" : code.replaceAll("\\s", "");
    if (!sixDigits(typed)) return new Check(false, user, false, null, 422, "Type the 6-digit code (numbers only)."); // not counted as a try
    boolean same = MessageDigest.isEqual(sha(challenge + ":" + typed).getBytes(StandardCharsets.UTF_8), String.valueOf(row.get("code_hash")).getBytes(StandardCharsets.UTF_8));
    if (!same) {
      long tries = J.num(row.get("attempts")) + 1;
      if (tries >= MAX_TRIES) {
        db.exec("DELETE FROM login_otps WHERE token_hash = ?", sha(challenge));
        return new Check(false, user, false, null, 429, "Too many wrong codes. Sign in again to get a new one.");
      }
      db.exec("UPDATE login_otps SET attempts = ? WHERE token_hash = ?", tries, sha(challenge));
      long left = MAX_TRIES - tries;
      return new Check(false, user, false, null, 401, "That code is wrong. " + left + (left == 1 ? " try" : " tries") + " left.");
    }
    db.exec("DELETE FROM login_otps WHERE token_hash = ?", sha(challenge));
    if (user == null || user.get("deleted_at") != null || J.bool(user.get("disabled")))
      return new Check(false, user, false, null, 403, "This account is disabled. Ask your admin.");
    return new Check(true, user, J.bool(row.get("remember")), String.valueOf(row.get("purpose")), 200, null);
  }

  /** A new code for the same challenge (at most every 30 seconds). */
  public Map<String, Object> resend(String challenge) {
    Map<String, Object> row = challenge == null || challenge.isBlank() ? null
        : db.one("SELECT token_hash, user_id, (expires_at < UTC_TIMESTAMP(3)) AS gone, "
            + "TIMESTAMPDIFF(SECOND, last_sent_at, UTC_TIMESTAMP(3)) AS since FROM login_otps WHERE token_hash = ?", sha(challenge));
    if (row == null || J.num(row.get("gone")) == 1) throw ApiException.bad("This code has expired. Sign in again.");
    long since = J.num(row.get("since"));
    if (since < RESEND_SECONDS) throw new ApiException(429, "Wait " + (RESEND_SECONDS - since) + " seconds before asking for a new code.");
    Map<String, Object> u = db.one("SELECT id, username, name, email, country_code, msisdn FROM users WHERE id = ? AND deleted_at IS NULL", row.get("user_id"));
    if (u == null) throw ApiException.bad("This code has expired. Sign in again.");
    String code = newCode();
    List<String> sent = send(u, code);
    db.exec("UPDATE login_otps SET code_hash = ?, otp = ?, attempts = 0, sent_to = ?, last_sent_at = UTC_TIMESTAMP(3), expires_at = ? WHERE token_hash = ?",
        sha(challenge + ":" + code), code, J.str(String.join(", ", sent), 200), J.utc(Instant.now().plusSeconds(validMinutes() * 60L)), sha(challenge));
    return answer(challenge, sent);
  }
}
