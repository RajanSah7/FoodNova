package com.foodnova.web;

import com.foodnova.domain.GuestSession;
import com.foodnova.domain.User;
import com.foodnova.repo.GuestSessionRepository;
import com.foodnova.repo.UserRepository;
import com.foodnova.security.AuthUser;
import com.foodnova.security.JwtService;
import com.foodnova.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final UserRepository users;
    private final GuestSessionRepository guests;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RateLimiter limiter;
    private final Clock clock;

    public AuthController(UserRepository users, GuestSessionRepository guests, PasswordEncoder encoder,
                          JwtService jwt, RateLimiter limiter, Clock clock) {
        this.users = users;
        this.guests = guests;
        this.encoder = encoder;
        this.jwt = jwt;
        this.limiter = limiter;
        this.clock = clock;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    public record GuestRequest(@NotBlank @Size(max = 60) String name,
                               @NotBlank @Pattern(regexp = "^[0-9+ ]{6,15}$", message = "must be a phone number") String phone,
                               String guestId) {}

    @PostMapping("/auth/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        if (!limiter.allow("login:" + DeviceKey.of(http), 20, Duration.ofMinutes(5)))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts. Wait a few minutes.");
        User u = users.findByUsername(req.username().trim().toLowerCase())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "BAD_LOGIN", "Wrong username or password"));
        Long canteenId = u.getCanteen() == null ? null : u.getCanteen().getId();
        AuthUser au = new AuthUser(u.getId(), null, u.getRole().name(), canteenId, u.getDisplayName());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", jwt.issue(au));
        out.put("role", au.role());
        out.put("name", u.getDisplayName());
        out.put("registerNo", u.getRegisterNo());
        out.put("canteenId", canteenId);
        return out;
    }

    /**
     * Guest entry: name + phone, nothing else. No signup, no OTP.
     * Returns a guest id the browser keeps in localStorage, plus a token.
     * Re-sending the stored guestId with the same phone resumes that session.
     */
    @PostMapping("/guest/session")
    @Transactional
    public Map<String, Object> guest(@Valid @RequestBody GuestRequest req, HttpServletRequest http) {
        String device = DeviceKey.of(http);
        LocalDateTime now = LocalDateTime.now(clock);
        String phone = req.phone().replaceAll("[^0-9+]", "");
        GuestSession g = req.guestId() == null ? null
                : guests.findById(req.guestId()).filter(x -> x.getPhone().equals(phone)).orElse(null);
        if (g == null) {
            if (!limiter.allow("guest-session:" + device, 5, Duration.ofHours(1)))
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many new visitors from this device");
            g = new GuestSession();
            g.setId(UUID.randomUUID().toString());
            g.setCreatedAt(now);
            g.setDeviceHash(device);
        }
        g.setName(req.name().trim());
        g.setPhone(phone);
        g.setLastSeenAt(now);
        guests.save(g);
        AuthUser au = new AuthUser(null, g.getId(), "GUEST", null, g.getName());
        return Map.of("token", jwt.issue(au), "guestId", g.getId(), "name", g.getName(), "role", "GUEST");
    }

    @GetMapping("/me")
    public AuthUser me(@AuthenticationPrincipal AuthUser me) {
        return me;
    }
}
