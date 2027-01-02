package com.apointy.auth_service.controllers;

import com.apointy.auth_service.configs.TokenHasher;
import com.apointy.auth_service.dtos.*;
import com.apointy.auth_service.models.RefreshToken;
import com.apointy.auth_service.models.User;
import com.apointy.auth_service.repositories.RefreshTokenRepository;
import com.apointy.auth_service.request.VerificationNotificationRequest;
import com.apointy.auth_service.services.AuthenticationService;
import com.apointy.auth_service.services.JwtService;
import com.apointy.auth_service.services.UserService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RequestMapping("/auth")
@RestController
@RequiredArgsConstructor
public class AuthenticationController {
    private final JwtService jwtService;
    private final AuthenticationService authenticationService;
    private final UserService userService;
    private final RestTemplate restTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final TokenHasher tokenHasher;
    private final RefreshTokenRepository refreshTokenRepository;

    @GetMapping
    public ResponseEntity<?> getUser(){
        return ResponseEntity.ok("Hello World from Auth Service");
    }

    @PostMapping("/signup")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterUserDto registerUserDto) {
        User registeredUser = authenticationService.signup(registerUserDto);
        return ResponseEntity.ok(UserResponseDto.toDto(registeredUser));
    }

    @PostMapping("/login")
    public ResponseEntity<?> authenticate(@RequestBody LoginUserDto loginUserDto, HttpServletResponse response) {
        User authenticatedUser = authenticationService.authenticate(loginUserDto);
        String accessToken = jwtService.createToken(authenticatedUser.getId().toString(), "access");
        String refreshToken = jwtService.createToken(authenticatedUser.getId().toString(), "refresh");

        ResponseCookie jwtCookie = ResponseCookie.from("refreshToken", refreshToken)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge((jwtService.getJwtExpirationRefreshToken() / 1000))
                .sameSite("None")
                .build();
        LocalDateTime expiry = LocalDateTime.now().plusMinutes(jwtService.getJwtExpirationRefreshToken()/(1000*60));
        RefreshToken token = new RefreshToken(tokenHasher.hash(refreshToken),UUID.randomUUID(), expiry, authenticatedUser);
        refreshTokenRepository.save(token);

        response.addHeader(HttpHeaders.SET_COOKIE, jwtCookie.toString());
        Map<String, Object> res = new HashMap<>();
        res.put("user", UserResponseDto.toDto(authenticatedUser));
        res.put("accessToken", accessToken);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@CookieValue(value = "refreshToken", required = false) String token) {

        if (token != null) {
          refreshTokenRepository.findByTokenHashAndRevokedAtIsNull(TokenHasher.hash(token))
          .ifPresent(rt -> {
              rt.setRevokedAt(LocalDateTime.now());
              refreshTokenRepository.save(rt);
          });
        }

        ResponseCookie cookie = ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge(0)
                .sameSite("None")
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(Map.of("message", "Logged out successfully"));
    }


    @GetMapping("/jwt")
    public ResponseEntity<?> verifyAuth(@RequestHeader("X-User-Id") Long userId) {
        User user = userService.findById(userId);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("User not found");
        }
        return ResponseEntity.ok(UserResponseDto.toDto(user));
    }
    
    @Transactional
    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(@CookieValue(value = "refreshToken", required = false) String token, HttpServletResponse response) {
        if (token == null) {
          return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("No refresh token");
        }
        String hashedToken = TokenHasher.hash(token);
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHashAndRevokedAtIsNull(hashedToken);
        if(!found.isPresent()) {
          refreshTokenRepository.findByTokenHash(hashedToken).ifPresent(old -> {
              if (old.getRevokedAt() != null) {
                  List<RefreshToken> family = refreshTokenRepository.findByFamilyIdAndRevokedAtIsNull(old.getFamilyId());
                  LocalDateTime now = LocalDateTime.now();
                  family.forEach(rt -> rt.setRevokedAt(now));
                  refreshTokenRepository.saveAll(family);
              }
          });

        ResponseCookie cookie = ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge(0)
                .sameSite("None")
                .build();

        
          return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.SET_COOKIE, cookie.toString()).body("Invalid refresh token");
        }
        RefreshToken refreshToken = found.get();
        refreshToken.setRevokedAt(LocalDateTime.now());
        refreshTokenRepository.save(refreshToken);

        if(refreshToken.getExpiresAt().isBefore(LocalDateTime.now())) {
          ResponseCookie cookie = ResponseCookie.from("refreshToken", "")
                  .httpOnly(true)
                  .secure(true)
                  .path("/")
                  .maxAge(0)
                  .sameSite("None")
                  .build();
          return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                  .header(HttpHeaders.SET_COOKIE, cookie.toString())
                  .body("Refresh token expired");
        }
        String accessToken = jwtService.createToken(refreshToken.getUser().getId().toString() ,"access");
        String newRefreshToken = jwtService.createToken(refreshToken.getUser().getId().toString(), "refresh");

        ResponseCookie jwtCookie = ResponseCookie.from("refreshToken", newRefreshToken)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge((jwtService.getJwtExpirationRefreshToken() / 1000))
                .sameSite("None")
                .build();
        LocalDateTime expiry = LocalDateTime.now().plusMinutes(jwtService.getJwtExpirationRefreshToken()/(1000*60));
        RefreshToken newToken = new RefreshToken(tokenHasher.hash(newRefreshToken), refreshToken.getFamilyId() ,expiry, refreshToken.getUser());
        refreshTokenRepository.save(newToken);

        response.addHeader(HttpHeaders.SET_COOKIE, jwtCookie.toString());
        Map<String, Object> res = new HashMap<>();
        res.put("accessToken", accessToken);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody VerifyDto verifyDto) {
        authenticationService.verifyAccount(verifyDto);
        return ResponseEntity.ok("Account verified");
    }

    @PostMapping("/resend")
    public ResponseEntity<?> resend(@RequestBody ResendDto resendDto) {
        authenticationService.resendVerificationCode(resendDto);
        return ResponseEntity.ok("Verification code resent successfully");
    }

    @PostMapping("/password-email")
    public ResponseEntity<?> sendResetPasswordEmail(@RequestBody PasswordEmailDto passwordEmailDto) {
        authenticationService.sendResetPasswordEmail(passwordEmailDto);
        return ResponseEntity.ok("If this email exists, a code was sent");
    }

    @PutMapping("/password-code")
    public ResponseEntity<?> checkPasswordVerificationCode(@RequestBody PasswordCodeDto passwordCodeDto) {
        authenticationService.checkPasswordVerificationCode(passwordCodeDto);
        return ResponseEntity.ok("Code verified successfully");
    }

    @PutMapping("/password-code-resend")
    public ResponseEntity<?> resendPasswordVerificationCode(@RequestBody PasswordCodeResendDto passwordCodeResendDto) {
        authenticationService.resendPasswordVerificationCode(passwordCodeResendDto);
        return ResponseEntity.ok("Code resent successfully");
    }

    @PutMapping("/password-reset")
    public ResponseEntity<?> resetPassword(@RequestBody PasswordResetDto passwordResetDto) {
        authenticationService.resetPassword(passwordResetDto);
        return ResponseEntity.ok("Password reset successfully");
    }

    @PostMapping("/google-sync")
    public ResponseEntity<?> syncGoogleUser(@RequestBody GoogleSyncDto googleSyncDto, HttpServletResponse responseHttp) {
        String googleUri = "https://www.googleapis.com/oauth2/v3/userinfo";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(googleSyncDto.getToken());
        HttpEntity<String> entity = new HttpEntity<>(headers);

        ResponseEntity<Map> response = restTemplate.exchange(
                googleUri, HttpMethod.GET, entity, Map.class
        );

        Map<String, Object> attributes = response.getBody();
        if (attributes == null || attributes.get("email") == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid Google token");
        }
        String email = (String) attributes.get("email");
        String name = (String) attributes.get("name");
        User user = authenticationService.processOAuthPostLogin(email, name, googleSyncDto.getRole());

        String accessToken = jwtService.createToken(user.getId().toString(), "access");
        String refreshToken = jwtService.createToken(user.getId().toString(), "refresh");

        LocalDateTime expiry = LocalDateTime.now().plusMinutes(jwtService.getJwtExpirationRefreshToken()/(1000*60));
        RefreshToken token = new RefreshToken(tokenHasher.hash(refreshToken),UUID.randomUUID(), expiry, user);
        refreshTokenRepository.save(token);
        ResponseCookie jwtCookie = ResponseCookie.from("refreshToken", refreshToken)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge((jwtService.getJwtExpirationRefreshToken() / 1000))
                .sameSite("None")
                .build();

        responseHttp.addHeader(HttpHeaders.SET_COOKIE, jwtCookie.toString());

        Map<String, Object> res = new HashMap<>();
        res.put("user", UserResponseDto.toDto(user));
        res.put("accessToken", accessToken);
        return ResponseEntity.ok(res);
    }
}
