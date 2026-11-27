package com.fintech.wallet.service;

import com.fintech.wallet.dto.request.LoginRequest;
import com.fintech.wallet.dto.request.RegisterRequest;
import com.fintech.wallet.dto.request.ChangePasswordRequest;
import com.fintech.wallet.dto.request.RefreshTokenRequest;
import com.fintech.wallet.dto.response.AuthResponse;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.RefreshToken;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.RefreshTokenRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.security.JwtTokenProvider;
import com.fintech.wallet.security.TokenBlacklist;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for AuthService.
 *
 * Tests cover:
 * - Register: success, duplicate email
 * - Login: success, bad credentials, deactivated account
 * - Refresh Token: success, invalid token, expired token
 * - Logout: success with token blacklisting
 * - Change Password: success, incorrect old password
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private TokenBlacklist tokenBlacklist;

    @InjectMocks
    private AuthService authService;

    private User testUser;

    @BeforeEach
    void setUp() {
        // Set refresh token expiration via reflection (normally injected by @Value)
        ReflectionTestUtils.setField(authService, "refreshTokenExpiration", 604800000L);

        testUser = User.builder()
                .id(1L)
                .email("test@fintech.com")
                .fullName("Test User")
                .passwordHash("$2a$12$hashedPassword")
                .isActive(true)
                .build();
    }

    // ==================== REGISTER TESTS ====================

    @Nested
    @DisplayName("Register Tests")
    class RegisterTests {

        @Test
        @DisplayName("Should register a new user successfully")
        void register_Success() {
            RegisterRequest request = RegisterRequest.builder()
                    .email("new@fintech.com")
                    .password("password123")
                    .fullName("New User")
                    .phone("0123456789")
                    .build();

            when(userRepository.existsByEmail("new@fintech.com")).thenReturn(false);
            when(passwordEncoder.encode("password123")).thenReturn("$2a$12$encoded");
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
                User u = invocation.getArgument(0);
                u.setId(2L);
                return u;
            });
            when(jwtTokenProvider.generateAccessToken("new@fintech.com")).thenReturn("jwt-access-token");
            when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
                RefreshToken rt = invocation.getArgument(0);
                rt.setId(1L);
                return rt;
            });

            AuthResponse response = authService.register(request);

            assertThat(response).isNotNull();
            assertThat(response.getAccessToken()).isEqualTo("jwt-access-token");
            assertThat(response.getUser().getEmail()).isEqualTo("new@fintech.com");
            assertThat(response.getUser().getFullName()).isEqualTo("New User");

            verify(userRepository).save(any(User.class));
            verify(passwordEncoder).encode("password123");
        }

        @Test
        @DisplayName("Should throw DuplicateResourceException when email exists")
        void register_DuplicateEmail() {
            RegisterRequest request = RegisterRequest.builder()
                    .email("existing@fintech.com")
                    .password("password123")
                    .fullName("Duplicate User")
                    .build();

            when(userRepository.existsByEmail("existing@fintech.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.register(request))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("Email already registered");

            verify(userRepository, never()).save(any());
        }
    }

    // ==================== LOGIN TESTS ====================

    @Nested
    @DisplayName("Login Tests")
    class LoginTests {

        @Test
        @DisplayName("Should login successfully with valid credentials")
        void login_Success() {
            LoginRequest request = LoginRequest.builder()
                    .email("test@fintech.com")
                    .password("password123")
                    .build();

            Authentication mockAuth = mock(Authentication.class);
            when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                    .thenReturn(mockAuth);
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(jwtTokenProvider.generateAccessToken(mockAuth)).thenReturn("jwt-token");
            when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
                RefreshToken rt = invocation.getArgument(0);
                rt.setId(1L);
                return rt;
            });

            AuthResponse response = authService.login(request);

            assertThat(response).isNotNull();
            assertThat(response.getAccessToken()).isEqualTo("jwt-token");
            assertThat(response.getUser().getEmail()).isEqualTo("test@fintech.com");

            // Verify old refresh tokens are revoked
            verify(refreshTokenRepository).revokeAllByUser(testUser);
        }

        @Test
        @DisplayName("Should throw BadCredentialsException for wrong password")
        void login_BadCredentials() {
            LoginRequest request = LoginRequest.builder()
                    .email("test@fintech.com")
                    .password("wrongpassword")
                    .build();

            when(authenticationManager.authenticate(any()))
                    .thenThrow(new BadCredentialsException("Bad credentials"));

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BadCredentialsException.class);
        }

        @Test
        @DisplayName("Should throw BadRequestException for deactivated account")
        void login_DeactivatedAccount() {
            testUser.setIsActive(false);

            LoginRequest request = LoginRequest.builder()
                    .email("test@fintech.com")
                    .password("password123")
                    .build();

            Authentication mockAuth = mock(Authentication.class);
            when(authenticationManager.authenticate(any())).thenReturn(mockAuth);
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("deactivated");
        }
    }

    // ==================== REFRESH TOKEN TESTS ====================

    @Nested
    @DisplayName("Refresh Token Tests")
    class RefreshTokenTests {

        @Test
        @DisplayName("Should refresh token successfully")
        void refreshToken_Success() {
            RefreshToken existingToken = RefreshToken.builder()
                    .id(1L)
                    .token("valid-refresh-token")
                    .user(testUser)
                    .expiryDate(Instant.now().plus(7, ChronoUnit.DAYS))
                    .revoked(false)
                    .build();

            RefreshTokenRequest request = RefreshTokenRequest.builder()
                    .refreshToken("valid-refresh-token")
                    .build();

            when(refreshTokenRepository.findByToken("valid-refresh-token")).thenReturn(Optional.of(existingToken));
            when(jwtTokenProvider.generateAccessToken("test@fintech.com")).thenReturn("new-jwt-token");
            when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
                RefreshToken rt = invocation.getArgument(0);
                rt.setId(2L);
                return rt;
            });

            AuthResponse response = authService.refreshToken(request);

            assertThat(response.getAccessToken()).isEqualTo("new-jwt-token");
            // Old token should be revoked (rotation)
            assertThat(existingToken.getRevoked()).isTrue();
        }

        @Test
        @DisplayName("Should throw BadRequestException for invalid refresh token")
        void refreshToken_Invalid() {
            RefreshTokenRequest request = RefreshTokenRequest.builder()
                    .refreshToken("nonexistent-token")
                    .build();

            when(refreshTokenRepository.findByToken("nonexistent-token")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.refreshToken(request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Invalid refresh token");
        }

        @Test
        @DisplayName("Should throw BadRequestException for expired refresh token")
        void refreshToken_Expired() {
            RefreshToken expiredToken = RefreshToken.builder()
                    .id(1L)
                    .token("expired-token")
                    .user(testUser)
                    .expiryDate(Instant.now().minus(1, ChronoUnit.DAYS)) // Expired
                    .revoked(false)
                    .build();

            RefreshTokenRequest request = RefreshTokenRequest.builder()
                    .refreshToken("expired-token")
                    .build();

            when(refreshTokenRepository.findByToken("expired-token")).thenReturn(Optional.of(expiredToken));

            assertThatThrownBy(() -> authService.refreshToken(request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("expired or revoked");
        }
    }

    // ==================== LOGOUT TESTS ====================

    @Nested
    @DisplayName("Logout Tests")
    class LogoutTests {

        @Test
        @DisplayName("Should logout and blacklist token")
        void logout_Success() {
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));

            authService.logout("test@fintech.com", "jwt-token-to-blacklist");

            verify(refreshTokenRepository).revokeAllByUser(testUser);
            verify(tokenBlacklist).blacklist("jwt-token-to-blacklist");
        }

        @Test
        @DisplayName("Should logout without blacklisting if no access token")
        void logout_NullToken() {
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));

            authService.logout("test@fintech.com", null);

            verify(refreshTokenRepository).revokeAllByUser(testUser);
            verify(tokenBlacklist, never()).blacklist(any());
        }
    }

    // ==================== CHANGE PASSWORD TESTS ====================

    @Nested
    @DisplayName("Change Password Tests")
    class ChangePasswordTests {

        @Test
        @DisplayName("Should change password successfully")
        void changePassword_Success() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .oldPassword("oldpass123")
                    .newPassword("newpass456")
                    .build();

            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("oldpass123", testUser.getPasswordHash())).thenReturn(true);
            when(passwordEncoder.encode("newpass456")).thenReturn("$2a$12$newHash");

            authService.changePassword("test@fintech.com", request);

            assertThat(testUser.getPasswordHash()).isEqualTo("$2a$12$newHash");
            verify(userRepository).save(testUser);
        }

        @Test
        @DisplayName("Should throw BadRequestException when old password is wrong")
        void changePassword_WrongOldPassword() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .oldPassword("wrongOldPass")
                    .newPassword("newpass456")
                    .build();

            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("wrongOldPass", testUser.getPasswordHash())).thenReturn(false);

            assertThatThrownBy(() -> authService.changePassword("test@fintech.com", request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Incorrect current password");

            verify(userRepository, never()).save(any());
        }
    }

    // ==================== TRANSACTION PIN TESTS ====================

    @Nested
    @DisplayName("Transaction PIN Tests")
    class TransactionPinTests {

        @Test
        @DisplayName("Should set transaction PIN successfully")
        void setTransactionPin_Success() {
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(passwordEncoder.encode("123456")).thenReturn("$2a$12$pinHash");
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            var response = authService.setTransactionPin("test@fintech.com", "123456");

            assertThat(response).isNotNull();
            assertThat(response.getHasTransactionPin()).isTrue();
            assertThat(testUser.getTransactionPinHash()).isEqualTo("$2a$12$pinHash");
            verify(userRepository).save(testUser);
        }

        @Test
        @DisplayName("Should throw BadRequestException when transaction PIN is already set")
        void setTransactionPin_AlreadySet() {
            testUser.setTransactionPinHash("$2a$12$existingPinHash");
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));

            assertThatThrownBy(() -> authService.setTransactionPin("test@fintech.com", "123456"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("already set");

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should change transaction PIN successfully")
        void changeTransactionPin_Success() {
            testUser.setTransactionPinHash("$2a$12$oldPinHash");
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("123456", "$2a$12$oldPinHash")).thenReturn(true);
            when(passwordEncoder.encode("654321")).thenReturn("$2a$12$newPinHash");
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            var response = authService.changeTransactionPin("test@fintech.com", "123456", "654321");

            assertThat(response).isNotNull();
            assertThat(testUser.getTransactionPinHash()).isEqualTo("$2a$12$newPinHash");
            verify(userRepository).save(testUser);
        }

        @Test
        @DisplayName("Should throw BadRequestException when old transaction PIN is incorrect")
        void changeTransactionPin_WrongOldPin() {
            testUser.setTransactionPinHash("$2a$12$oldPinHash");
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("111111", "$2a$12$oldPinHash")).thenReturn(false);

            assertThatThrownBy(() -> authService.changeTransactionPin("test@fintech.com", "111111", "654321"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Incorrect old transaction PIN");

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should throw BadRequestException when changing PIN that was not set")
        void changeTransactionPin_NotSet() {
            when(userRepository.findByEmail("test@fintech.com")).thenReturn(Optional.of(testUser));

            assertThatThrownBy(() -> authService.changeTransactionPin("test@fintech.com", "123456", "654321"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("not set yet");

            verify(userRepository, never()).save(any());
        }
    }
}
