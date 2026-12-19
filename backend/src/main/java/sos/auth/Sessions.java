package sos.auth;

import jakarta.servlet.http.*;
import java.io.IOException;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.beans.factory.annotation.Value;
import sos.controller.DeliveryController;
import sos.controller.InventoryController;
import sos.controller.InventoryImportController;
import sos.controller.SosController;
import sos.controller.SosAlternativeController;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/auth")
public class Sessions implements WebMvcConfigurer, HandlerInterceptor {
  public record User(String username, String role, int sellerId) {
    // Existing accounts retain their original landing workspace and the same seller identity.
    @com.fasterxml.jackson.annotation.JsonProperty
    public List<String> workspaces() {
      return sellerId > 0 && Set.of("buyer", "supplier").contains(role)
          ? List.of("buyer", "supplier") : List.of(role);
    }

    User inWorkspace(String requested) {
      if (requested == null || role.equals(requested)) return this;
      if (!workspaces().contains(requested)) throw new ResponseStatusException(FORBIDDEN);
      return new User(username, requested, sellerId);
    }
  }
  record Credentials(String username, String password, String role, String invitation,
      String email, String mobile) {}
  private final AccountStore store;
  private final String invitation;
  private final SecureRandom random = new SecureRandom();
  private final String dummy = encode("unused password");
  private final Map<String, Integer> attempts = new HashMap<>();
  private long window;

  Sessions(AccountStore store, @Value("${TECHNICIAN_INVITE:}") String invitation) {
    this.store = store;
    this.invitation = invitation;
  }

  @Override public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this);
  }

  // Scope this module to the participating HTTP controllers. External webhook
  // integrations use their own provider verification and never use browser cookies.
  private static final Set<Class<?>> PROTECTED = Set.of(Sessions.class, Access.class, DeliveryController.class,
      InventoryController.class, InventoryImportController.class, SosController.class, SosAlternativeController.class);

  @Override public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler)
      throws IOException {
    if (!(handler instanceof HandlerMethod method)
        || PROTECTED.stream().noneMatch(type -> type.isAssignableFrom(method.getBeanType()))) return true;
    res.setHeader("Cache-Control", "no-store");
    boolean entry = method.getBeanType() == Sessions.class
        && Set.of("register", "redeemInvitation", "login").contains(method.getMethod().getName());
    if (!entry) {
      var session = req.getSession(false);
      if (session == null || !(session.getAttribute("account") instanceof User user)) {
        res.sendError(401);
        return false;
      }
      // A tab can select a granted workspace, never a different account or seller ID.
      req.setAttribute("actor", user.inWorkspace(req.getHeader("X-Workspace")));
      String expected = req.getHeader("X-Account");
      if (expected != null && !expected.equals(user.username())) {
        res.sendError(401);
        return false;
      }
    }
    // Require a non-simple request under the exact-origin CORS policy, including for login.
    if (!Set.of("GET","HEAD").contains(req.getMethod())
        && !"1".equals(req.getHeader("X-PartSaathi"))) {
      res.sendError(403);
      return false;
    }
    return true;
  }

  private synchronized void limit(HttpServletRequest req) {
    long minute = System.currentTimeMillis() / 60000;
    if (window != minute) { attempts.clear(); window = minute; }
    if (attempts.merge(req.getRemoteAddr(), 1, Integer::sum) > 20)
      throw new ResponseStatusException(TOO_MANY_REQUESTS);
  }

  static String normalize(String raw) {
    return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
  }

  private byte[] derive(String password, byte[] salt) {
    var spec = new PBEKeySpec(password.toCharArray(), salt, 600000, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Password hashing unavailable", e);
    } finally { spec.clearPassword(); }
  }

  private String encode(String password) {
    byte[] salt = new byte[16];
    random.nextBytes(salt);
    return HexFormat.of().formatHex(salt) + "." + HexFormat.of().formatHex(derive(password, salt));
  }

  private User start(AccountStore.Account account, HttpServletRequest req) {
    var old = req.getSession(false);
    if (old != null) old.invalidate();
    User user = new User(account.username(), account.role(), account.sellerId());
    req.getSession().setAttribute("account", user);
    return user;
  }

  @PostMapping("/register")
  User register(@RequestBody Credentials body, HttpServletRequest req) {
    String role = normalize(body.role());
    if (role.isEmpty()) role = "buyer";
    if (!Set.of("buyer", "supplier").contains(role)) throw new ResponseStatusException(FORBIDDEN);
    return createAccount(body, req, role);
  }

  @PostMapping("/technician-invitations/redeem")
  User redeemInvitation(@RequestBody Credentials body, HttpServletRequest req) {
    limit(req);
    if (invitation.length() < 24 || !invitation.equals(body.invitation()))
      throw new ResponseStatusException(FORBIDDEN);
    return createAccount(body, req, "technician");
  }

  private User createAccount(Credentials body, HttpServletRequest req, String role) {
    if (!role.equals("technician")) limit(req);
    String name = normalize(body.username());
    if (!name.matches("[a-z0-9][a-z0-9_.-]{2,31}"))
      throw new IllegalArgumentException("Use 3–32 letters, numbers, dots, underscores or hyphens");
    if (body.password() == null || body.password().isBlank()
        || body.password().length() < 15 || body.password().length() > 128)
      throw new IllegalArgumentException("Use a password of 15–128 characters");
    var contact = role.equals("technician")
        ? new RegistrationContact(null, null)
        : RegistrationContact.parse(body.email(), body.mobile());
    try {
      return start(store.register(name, role, encode(body.password()), contact), req);
    } catch (DataIntegrityViolationException conflict) {
      throw new IllegalStateException("Username unavailable");
    }
  }

  @PostMapping("/login")
  User login(@RequestBody Credentials body, HttpServletRequest req) {
    limit(req);
    var account = store.find(normalize(body.username()));
    String hash = account == null ? dummy : account.passwordHash();
    if (body.password() == null || body.password().length() > 128
        || !MessageDigest.isEqual(derive(body.password(), HexFormat.of().parseHex(hash, 0, 32)),
            HexFormat.of().parseHex(hash.substring(33))) || account == null)
      throw new ResponseStatusException(UNAUTHORIZED);
    return start(account, req);
  }

  @GetMapping("/me")
  User me(@RequestAttribute("actor") User user) { return user; }

  @PostMapping("/logout")
  void logout(HttpSession session) { session.invalidate(); }
}
