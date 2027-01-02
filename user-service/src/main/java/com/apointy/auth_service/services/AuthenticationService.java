package com.apointy.auth_service.services;

import com.apointy.auth_service.configs.TokenHasher;
import com.apointy.auth_service.dtos.*;
import com.apointy.auth_service.enums.UserRole;
import com.apointy.auth_service.exceptions.UserDisabledException;
import com.apointy.auth_service.models.RefreshToken;
import com.apointy.auth_service.models.User;
import com.apointy.auth_service.repositories.RefreshTokenRepository;
import com.apointy.auth_service.repositories.UserRepository;
import com.apointy.auth_service.request.VerificationNotificationRequest;

import jakarta.transaction.Transactional;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class AuthenticationService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecureRandom random =  new SecureRandom();
    private final BusinessService businessService;
    private final RabbitTemplate rabbitTemplate;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenHasher tokenHasher;

    public AuthenticationService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager, BusinessService businessService, RabbitTemplate rabbitTemplate, RefreshTokenRepository refreshTokenRepository, TokenHasher tokenHasher) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.businessService = businessService;
        this.rabbitTemplate = rabbitTemplate;
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenHasher = tokenHasher;
    }

    public User signup(RegisterUserDto input) {
        if(!input.getPassword().equals(input.getPasswordConfirmation())) throw new RuntimeException("Passwords don't match");
        Optional<User> optionalUser = userRepository.findByEmail(input.getEmail());
        if(optionalUser.isPresent()) throw new RuntimeException("User already exists");
        User user = new User(input.getFullName(), input.getEmail(), passwordEncoder.encode(input.getPassword()), UserRole.valueOf(input.getRole().toUpperCase()));
        if(user.getRole() == UserRole.BUSINESS_OWNER) businessService.initiateBusiness(user);
        String code = generateVerificationCode();
        user.setVerificationCode(tokenHasher.hash(code));
        user.setVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5));
        userRepository.save(user);
        VerificationNotificationRequest request = new VerificationNotificationRequest(user.getEmail(), user.getFullName(), code);
        rabbitTemplate.convertAndSend("notificationExchange", "notification.email.user.account-verification", request);
        return user;
    }

    public User authenticate(LoginUserDto input) {
        User user = userRepository.findByEmail(input.getEmail()).orElseThrow(() -> new RuntimeException("Bad credentials"));
        if(!user.isEnabled()) {
            resendVerificationCode(new ResendDto(user.getId()));
            throw new UserDisabledException("User is disabled", user.getId());
        }
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        input.getEmail(),
                        input.getPassword()
                )
        );
        return user;
    }

    public void verifyAccount(VerifyDto verifyDto) {
        User user = userRepository.findById(verifyDto.getUserId()).orElseThrow(() -> new RuntimeException("User not found"));

        if (user.getVerificationCode() == null
                || user.getVerificationCodeExpiresAt() == null
                || !LocalDateTime.now().isBefore(user.getVerificationCodeExpiresAt())) {
            throw new RuntimeException("Verification code has expired");
        }
        if (!user.getVerificationCode().equals(TokenHasher.hash(verifyDto.getVerificationCode()))) {
            user.setVerificationCodeTries(user.getVerificationCodeTries()+1);
            if(user.getVerificationCodeTries() >= 5) {
              user.setVerificationCode(null);    
              user.setVerificationCodeExpiresAt(null);
              user.setVerificationCodeTries(0);
            }
            userRepository.save(user);
            throw new RuntimeException("Codes do not match");
        }
        user.setEnabled(true);
        user.setVerificationCodeTries(0);
        user.setVerificationCodeExpiresAt(null);
        user.setVerificationCode(null);
        userRepository.save(user);
    }

    public void resendVerificationCode(ResendDto resendDto) {
        User user = userRepository.findById(resendDto.getUserId()).orElseThrow(() -> new RuntimeException("User not found"));
        String code = generateVerificationCode();
        user.setVerificationCode(tokenHasher.hash(code));
        user.setVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5));
        user.setVerificationCodeTries(0);
        userRepository.save(user);
        VerificationNotificationRequest request = new VerificationNotificationRequest(user.getEmail(), user.getFullName(), code);
        rabbitTemplate.convertAndSend("notificationExchange", "notification.email.user.account-verification", request);
    }

    public void sendResetPasswordEmail(PasswordEmailDto passwordEmailDto) {
        User user = userRepository.findByEmail(passwordEmailDto.getEmail()).orElse(null);
        if (user == null) return;
        String code = generateVerificationCode();
        user.setPasswordVerificationCode(tokenHasher.hash(code));
        user.setPasswordVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5));
        user.setPasswordCodeTries(0);
        userRepository.save(user);
        VerificationNotificationRequest request = new VerificationNotificationRequest(user.getEmail(), user.getFullName(), code);
        rabbitTemplate.convertAndSend("notificationExchange", "notification.email.user.password-verification", request);
    }

    public void checkPasswordVerificationCode(PasswordCodeDto passwordCodeDto) {
        User user = userRepository.findByEmail(passwordCodeDto.getEmail()).orElseThrow(() -> new RuntimeException("User not found"));
        if (user.getPasswordVerificationCode() == null
                || user.getPasswordVerificationCodeExpiresAt() == null
                || !LocalDateTime.now().isBefore(user.getPasswordVerificationCodeExpiresAt())) {
            throw new RuntimeException("Password verification code has expired");
        }
        if(!user.getPasswordVerificationCode().equals(tokenHasher.hash(passwordCodeDto.getCode())))  {
            user.setPasswordCodeTries(user.getPasswordCodeTries()+1);
            if(user.getPasswordCodeTries() >= 5) {
              user.setPasswordVerificationCode(null);    
              user.setPasswordVerificationCodeExpiresAt(null);
              user.setPasswordCodeTries(0);
            }  
            userRepository.save(user);
            throw new RuntimeException("Password verification code does not match");
        }
        user.setPasswordVerificationCode(null);
        user.setPasswordVerificationCodeExpiresAt(null);
        user.setPasswordCodeTries(0);
        user.setPasswordValidation(true);
        userRepository.save(user);
    }

    public void resendPasswordVerificationCode(PasswordCodeResendDto passwordCodeResendDto) {
        User user = userRepository.findByEmail(passwordCodeResendDto.getEmail()).orElseThrow(() -> new RuntimeException("User not found"));
        String code = generateVerificationCode();
        user.setPasswordVerificationCode(tokenHasher.hash(code));
        user.setPasswordVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5));
        user.setPasswordCodeTries(0);
        userRepository.save(user);
        VerificationNotificationRequest request = new VerificationNotificationRequest(user.getEmail(), user.getFullName(), code);
        rabbitTemplate.convertAndSend("notificationExchange", "notification.email.user.password-verification", request);
    }
    
    @Transactional
    public void resetPassword(PasswordResetDto passwordResetDto) {
        if(!passwordResetDto.getPassword().equals(passwordResetDto.getPasswordConfirmation())) throw new RuntimeException("Passwords don't match");
        User user = userRepository.findByEmail(passwordResetDto.getEmail()).orElseThrow(() -> new RuntimeException("User not found"));
        if(!user.isPasswordValidation()) throw new RuntimeException("Password validation failed");
        user.setPassword(passwordEncoder.encode(passwordResetDto.getPassword()));
        user.setPasswordValidation(false);
        user.setPasswordVerificationCodeExpiresAt(null);
        user.setPasswordVerificationCode(null);

        List<RefreshToken> active = refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getId());
        LocalDateTime now = LocalDateTime.now();
        active.forEach(rt -> rt.setRevokedAt(now));
        refreshTokenRepository.saveAll(active);
        userRepository.save(user);
    }

    public User processOAuthPostLogin(String email, String name, String role) {
        User user = userRepository.findByEmail(email).orElse(null);
        if(user != null && user.getProvider().equals("credentials")) throw new RuntimeException("You can log in only using credentials to this account");
        if(user != null) return user;
        user = new User(name, email, passwordEncoder.encode("google"),  UserRole.valueOf(role.toUpperCase()));
        if(user.getRole() == UserRole.BUSINESS_OWNER) businessService.initiateBusiness(user);
        user.setEnabled(true);
        user.setProvider("google");
        userRepository.save(user);
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email,
                        "google"
                )
        );
        return user;
    }

    public String generateVerificationCode() {
        String code = String.valueOf(random.nextInt(900000) + 100000);
        return code;
    }
}
