package com.fintech.wallet.controller;

import com.fintech.wallet.config.SecurityConfig;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.exception.GlobalExceptionHandler;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.security.CustomUserDetailsService;
import com.fintech.wallet.security.JwtAuthenticationFilter;
import com.fintech.wallet.security.JwtTokenProvider;
import com.fintech.wallet.security.TokenBlacklist;
import com.fintech.wallet.service.AdminService;
import com.fintech.wallet.service.AuthService;
import com.fintech.wallet.service.PayOSService;
import com.fintech.wallet.service.TransactionService;
import com.fintech.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import vn.payos.PayOS;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@ContextConfiguration(classes = {SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class,
        AuthController.class, AdminController.class, WalletController.class, TransactionController.class, PayOSController.class})
class AccountAccessTest {

    @Autowired private MockMvc mvc;
    @MockBean private JwtTokenProvider tokens;
    @MockBean private CustomUserDetailsService userDetails;
    @MockBean private TokenBlacklist tokenBlacklist;
    @MockBean private UserRepository users;
    @MockBean private AuthService auth;
    @MockBean private AdminService admin;
    @MockBean private WalletService wallets;
    @MockBean private TransactionService transactions;
    @MockBean private PayOSService payOSService;
    @MockBean private PayOS payOS;

    @Test
    @WithMockUser(username = "ops@example.test", roles = "ADMIN")
    void staffCanReadOwnProfileButCannotUseWalletOrPin() throws Exception {
        when(auth.getProfile("ops@example.test")).thenReturn(
                UserResponse.builder().email("ops@example.test").role(UserRole.ADMIN).build());
        mvc.perform(get("/api/auth/me")).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mvc.perform(get("/api/wallets/me")).andExpect(status().isForbidden());
        mvc.perform(post("/api/wallets")).andExpect(status().isForbidden());
        mvc.perform(post("/api/transactions/deposit")).andExpect(status().isForbidden());
        mvc.perform(post("/api/payos/create-payment")).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/set-transaction-pin")).andExpect(status().isForbidden());
        verifyNoInteractions(wallets, transactions, payOSService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void customerCannotUseAdminOrDirectCredit() throws Exception {
        mvc.perform(get("/api/admin/stats")).andExpect(status().isForbidden());
        mvc.perform(post("/api/transactions/deposit")).andExpect(status().isGone());
        verifyNoInteractions(admin, transactions);
    }

    @Test
    void anonymousAccessDoesNotReachSimulationOrPersonalSettings() throws Exception {
        mvc.perform(post("/api/payos/webhook-simulate")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/change-password")).andExpect(status().isUnauthorized());
        verifyNoInteractions(auth, payOSService);
    }

    @Test
    void unverifiedProviderCallbackCannotReachLedgerConfirmation() throws Exception {
        when(payOSService.isProviderConfigured()).thenReturn(true);
        mvc.perform(post("/api/payos/webhook").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(payOSService).isProviderConfigured();
        verifyNoMoreInteractions(payOSService);
    }
}
