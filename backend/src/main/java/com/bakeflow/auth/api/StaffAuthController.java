package com.bakeflow.auth.api;

import com.bakeflow.auth.AuthPermissions;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.api.dto.AuthTokenResponse;
import com.bakeflow.auth.api.dto.ChangePasswordRequest;
import com.bakeflow.auth.api.dto.LoginRequest;
import com.bakeflow.auth.api.dto.StaffProfileResponse;
import com.bakeflow.auth.application.IssuedSession;
import com.bakeflow.auth.application.LoginOutcome;
import com.bakeflow.auth.application.StaffAuthenticationService;
import com.bakeflow.auth.application.StaffPasswordService;
import com.bakeflow.auth.application.StaffProfileService;
import com.bakeflow.auth.domain.AuthErrorCode;
import com.bakeflow.auth.infrastructure.security.RefreshCookieFactory;
import com.bakeflow.shared.error.ProblemDetailFactory;
import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Staff authentication (auth-api.md). All responses carry {@code Cache-Control: no-store}. */
@RestController
@RequestMapping(RefreshCookieFactory.PATH)
@Tag(name = "Staff authentication")
public class StaffAuthController {

    static final String LOGIN_FAILED_DETAIL = "Invalid username or password, or the account is temporarily locked."
            + " Try again later or contact your manager.";
    static final String SESSION_ENDED_DETAIL = "Your session has ended. Please sign in again.";
    static final String CURRENT_PASSWORD_DETAIL =
            "The current password is incorrect, or the account is temporarily" + " locked.";

    private final StaffAuthenticationService authentication;
    private final StaffPasswordService passwords;
    private final StaffProfileService profiles;
    private final RefreshCookieFactory cookies;

    public StaffAuthController(
            StaffAuthenticationService authentication,
            StaffPasswordService passwords,
            StaffProfileService profiles,
            RefreshCookieFactory cookies) {
        this.authentication = authentication;
        this.passwords = passwords;
        this.profiles = profiles;
        this.cookies = cookies;
    }

    @PostMapping("/login")
    @PublicEndpoint
    @Operation(summary = "Log in with username and password")
    public ResponseEntity<Object> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        LoginOutcome outcome = authentication.login(
                body.username(), body.password(), request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
        if (outcome instanceof LoginOutcome.Succeeded(IssuedSession session)) {
            return withSession(session);
        }
        return problem(request, AuthErrorCode.LOGIN_FAILED, LOGIN_FAILED_DETAIL, false);
    }

    @PostMapping("/refresh")
    @PublicEndpoint
    @Operation(summary = "Rotate the refresh cookie and get a new access token")
    public ResponseEntity<Object> refresh(HttpServletRequest request) {
        StaffAuthenticationService.RefreshOutcome outcome = authentication.refresh(refreshCookie(request));
        if (outcome instanceof StaffAuthenticationService.RefreshOutcome.Succeeded(IssuedSession session)) {
            return withSession(session);
        }
        return problem(request, AuthErrorCode.REFRESH_TOKEN_INVALID, SESSION_ENDED_DETAIL, true);
    }

    @PostMapping("/logout")
    @PublicEndpoint
    @Operation(summary = "End the current session")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        authentication.logout(refreshCookie(request));
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .build();
    }

    @GetMapping("/me")
    @RequiresPermission(AuthPermissions.AUTH_PROFILE_VIEW_OWN)
    @Operation(summary = "The signed-in staff member")
    public ResponseEntity<StaffProfileResponse> me(@AuthenticationPrincipal AuthenticatedStaff caller) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.me(caller));
    }

    @PostMapping("/me/password")
    @RequiresPermission(AuthPermissions.AUTH_PASSWORD_CHANGE_OWN)
    @Operation(summary = "Change own password; signs out all other sessions")
    public ResponseEntity<Object> changePassword(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @Valid @RequestBody ChangePasswordRequest body,
            HttpServletRequest request) {
        StaffPasswordService.ChangeOutcome outcome = passwords.changeOwnPassword(
                caller,
                body.currentPassword(),
                body.newPassword(),
                request.getHeader(HttpHeaders.USER_AGENT),
                request.getRemoteAddr());
        if (outcome instanceof StaffPasswordService.ChangeOutcome.Changed(IssuedSession session)) {
            return withSession(session);
        }
        return problem(request, AuthErrorCode.CURRENT_PASSWORD_INCORRECT, CURRENT_PASSWORD_DETAIL, false);
    }

    // ---------- helpers ----------

    private ResponseEntity<Object> withSession(IssuedSession session) {
        AuthTokenResponse body = session.body();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.SET_COOKIE,
                        cookies.create(session.refreshToken(), session.cookieMaxAge())
                                .toString())
                .body(body);
    }

    private ResponseEntity<Object> problem(
            HttpServletRequest request, AuthErrorCode code, String detail, boolean clearCookie) {
        ProblemDetail problem = ProblemDetailFactory.create(code, detail, request.getRequestURI());
        ResponseEntity.BodyBuilder builder =
                ResponseEntity.status(code.status()).cacheControl(CacheControl.noStore());
        if (clearCookie) {
            builder.header(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        }
        return builder.body(problem);
    }

    private @Nullable String refreshCookie(HttpServletRequest request) {
        Cookie[] all = request.getCookies();
        if (all == null) {
            return null;
        }
        return Arrays.stream(all)
                .filter(c -> cookies.cookieName().equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
