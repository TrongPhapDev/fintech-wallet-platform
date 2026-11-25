package com.fintech.wallet.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeTransactionPinRequest {

    @NotBlank(message = "Current transaction PIN is required")
    @Pattern(regexp = "^\\d{6}$", message = "Current transaction PIN must be exactly 6 digits")
    private String oldPin;

    @NotBlank(message = "New transaction PIN is required")
    @Pattern(regexp = "^\\d{6}$", message = "New transaction PIN must be exactly 6 digits")
    private String newPin;
}
