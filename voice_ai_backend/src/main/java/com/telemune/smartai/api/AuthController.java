package com.telemune.smartai.api;

import com.telemune.smartai.service.AgentService;
import com.telemune.smartai.service.AppConfigService;
import com.telemune.smartai.service.AuthService;
import com.telemune.smartai.service.LogService;
import com.telemune.smartai.service.SignInService;
import com.telemune.smartai.util.J;
import com.telemune.smartai.web.ApiException;
import com.telemune.smartai.web.Ctx;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Sign in, self sign-up, sign out, who am I, change my password. */
@RestController
public class AuthController {
  private final AuthService auth;
  private final AgentService agents;
  private final AppConfigService config;
  private final LogService logs;
  private final SignInService signIn;

  public AuthController(AuthService auth, AgentService agents, AppConfigService config, LogService logs, SignInService signIn) {
    this.signIn = signIn;
    this.auth = auth;
    this.agents = agents;
    this.config = config;
    this.logs = logs;
  }

  @GetMapping("/api/health")
  Map<String, Object> health() {
    return J.map("ok", true);
  }

  @GetMapping("/api/auth-options")
  Map<String, Object> options() {
    Map<String, Object> cfg = config.app();
    return J.map("allowSignup", J.bool(J.get(cfg, "auth.allowSignup")), "appName", J.get(cfg, "branding.appName"), "tagline", J.get(cfg, "branding.tagline"),
        "theme", J.map("name", J.get(cfg, "branding.theme.name"), "motion", J.get(cfg, "branding.theme.motion")), // site theme (themes.js)
        "signIn", signIn.publicSettings(), // OTP step, idle sign-out, default country code
        "countryCodes", config.countryCodes()); // for the sign-up mobile number
  }

  /**
   * Username + password. With an OTP channel on (otp_enabled_wp / _sms / _mail, or test_otp_enabled), no session yet: a code goes out and
   * the answer is {otp: true, challenge, sentTo[]}; POST /api/login/otp {challenge, code} then finishes the sign-in.
   */
  @PostMapping("/api/login")
  ResponseEntity<Map<String, Object>> login(@RequestBody(required = false) Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx, HttpServletRequest req) {
    Map<String, Object> b = body == null ? Map.of() : body;
    String username = J.str(b.get("username"), 64).toLowerCase();
    String ua = req.getHeader("User-Agent");
    try {
      if (!signIn.required()) {
        AuthService.Session s = auth.login(b.get("username"), b.get("password"), J.bool(b.get("remember")), ctx.ip, ua);
        logs.activity(ctx, "auth.login", username, J.map("remember", J.bool(b.get("remember"))), (String) s.user().get("id"), username);
        return signedIn(s, 200);
      }
      Map<String, Object> u = auth.checkCredentials(b.get("username"), b.get("password"), ctx.ip, ua);
      Map<String, Object> r = signIn.start(u, J.bool(b.get("remember")), ctx.ip, "login");
      auth.note(username, (String) u.get("id"), ctx.ip, ua, true, "password ok, code sent");
      logs.activity(ctx, "auth.otp_sent", username, J.map("sentTo", r.get("sentTo"), "test", r.get("test")), (String) u.get("id"), username);
      return ResponseEntity.ok(r);
    } catch (ApiException e) {
      logs.activity(ctx, "auth.login_failed", username, J.map("reason", e.getMessage()), null, username);
      throw e;
    }
  }

  /** The code from WhatsApp / SMS / email (or the test code): finishes the sign-in (or sign-up) and sets the session cookie. */
  @PostMapping("/api/login/otp")
  ResponseEntity<Map<String, Object>> loginCode(@RequestBody(required = false) Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx, HttpServletRequest req) {
    Map<String, Object> b = body == null ? Map.of() : body;
    String ua = req.getHeader("User-Agent");
    SignInService.Check c = signIn.verify(J.str(b.get("challenge")), J.str(b.get("code")));
    String username = c.user() == null ? "" : J.str(c.user().get("username"));
    String userId = c.user() == null ? null : (String) c.user().get("id");
    if (!c.ok()) {
      if (c.status() == 422) throw new ApiException(422, c.error()); // not 6 digits: not a try
      if (c.user() != null) auth.note(username, userId, ctx.ip, ua, false, J.str(c.error(), 80).startsWith("That code is wrong") ? "wrong code" : J.str(c.error(), 80));
      logs.activity(ctx, "auth.otp_failed", username, J.map("reason", c.error()), userId, username);
      throw new ApiException(c.status(), c.error());
    }
    auth.note(username, userId, ctx.ip, ua, true, c.remember() ? "ok, code (remember me)" : "ok, code");
    AuthService.Session s = auth.startSession(auth.getUser(userId), c.remember(), ctx.ip, ua);
    logs.activity(ctx, "signup".equals(c.purpose()) ? "auth.signup_verified" : "auth.login", username, J.map("remember", c.remember(), "otp", true), userId, username);
    return signedIn(s, 200);
  }

  /** A new code for the same sign-in (at most every 30 seconds). */
  @PostMapping("/api/login/otp/resend")
  Map<String, Object> resendCode(@RequestBody(required = false) Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    Map<String, Object> r = signIn.resend(J.str((body == null ? Map.<String, Object>of() : body).get("challenge")));
    logs.activity(ctx, "auth.otp_resent", "", J.map("sentTo", r.get("sentTo")), null, null);
    return r;
  }

  private ResponseEntity<Map<String, Object>> signedIn(AuthService.Session s, int status) {
    return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, AuthService.sessionCookie(s.token(), s.maxAge()))
        .body(J.map("ok", true, "user", s.user(), "next", AuthService.isStaff(s.user().get("role")) ? "admin.html" : "./")); // relative: works at / and under a folder
  }

  /** Self sign-up (role 2). Max 5 new accounts per IP per hour. Can be switched off: app_config.auth.allowSignup. */
  @PostMapping("/api/signup")
  ResponseEntity<Map<String, Object>> signup(@RequestBody(required = false) Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx, HttpServletRequest req) {
    if (!J.bool(J.get(config.app(), "auth.allowSignup"))) throw ApiException.forbidden("Sign-up is closed. Ask your admin for an account.");
    if (auth.recentSignups(ctx.ip) >= 5) throw new ApiException(429, "Too many new accounts from here. Try again later.");
    Map<String, Object> b = body == null ? Map.of() : body;
    if (!J.str(b.get("password")).equals(J.str(b.get("confirm")))) throw ApiException.bad("The passwords don't match.");
    Map<String, Object> user = auth.createUser(J.map("username", b.get("username"), "name", b.get("name"), "email", b.get("email"), "password", b.get("password"),
        "countryCode", b.get("countryCode"), "msisdn", b.get("msisdn")), "self");
    logs.activity(ctx, "auth.signup", (String) user.get("username"), J.map("name", user.get("name"), "email", J.blank(user.get("email")) ? null : user.get("email"),
        "mobile", J.blank(user.get("msisdn")) ? null : "+" + user.get("countryCode") + " …" + J.str(user.get("msisdn")).substring(Math.max(0, J.str(user.get("msisdn")).length() - 4))),
        (String) user.get("id"), (String) user.get("username"));
    if (signIn.required()) { // the account exists; the code confirms the number and finishes the sign-in
      try {
        return ResponseEntity.status(201).body(signIn.start(auth.getUser((String) user.get("id")), J.bool(b.get("remember")), ctx.ip, "signup"));
      } catch (ApiException e) {
        throw new ApiException(e.status, "Your account was created, but " + Character.toLowerCase(e.getMessage().charAt(0)) + e.getMessage().substring(1));
      }
    }
    AuthService.Session s = auth.startSession(user, J.bool(b.get("remember")), ctx.ip, req.getHeader("User-Agent"));
    return ResponseEntity.status(201).header(HttpHeaders.SET_COOKIE, AuthService.sessionCookie(s.token(), s.maxAge()))
        .body(J.map("ok", true, "user", s.user(), "next", "./"));
  }

  @PostMapping("/api/logout")
  ResponseEntity<Map<String, Object>> logout(@RequestAttribute("ctx") Ctx ctx, HttpServletRequest req) {
    var found = com.telemune.smartai.web.ApiFilter.validSession(req, auth);
    String token = found == null ? null : found.getKey();
    Map<String, Object> user = found == null ? null : found.getValue();
    if (user != null) {
      auth.logout(token);
      logs.activity(ctx, "auth.logout", (String) user.get("username"), null, (String) user.get("id"), (String) user.get("username"));
    }
    return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, AuthService.clearCookie()).body(J.map("ok", true));
  }

  @GetMapping("/api/me")
  Map<String, Object> me(@RequestAttribute("ctx") Ctx ctx) {
    Map<String, Object> me = ctx.isSuper() ? ctx.user : AuthService.visibleTo(ctx.user, false, auth.superIds()); // no SuperAdmin traces
    return J.map("user", me, "access", AuthService.effective(ctx.user)); // what this account may see
  }

  @PostMapping("/api/me/password")
  Map<String, Object> password(@RequestBody Map<String, Object> body, @RequestAttribute("ctx") Ctx ctx) {
    auth.changeOwnPassword(ctx.userId(), body.get("current"), body.get("next"));
    logs.activity(ctx, "auth.password_change", ctx.username(), null);
    return J.map("ok", true);
  }
}
