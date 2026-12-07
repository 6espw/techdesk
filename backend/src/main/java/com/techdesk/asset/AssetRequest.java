package com.techdesk.asset;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/assets} and {@code PUT /api/assets/{id}}. */
public record AssetRequest(
        @NotBlank @Size(max = 30)
        @Pattern(regexp = "^[A-Za-z0-9-]+$", message = "may contain only letters, digits and '-'")
        String assetTag,
        @NotBlank @Size(max = 150) String name,
        @NotNull AssetType assetType,
        @NotNull AssetStatus status,
        @Size(max = 100) String manufacturer,
        @Size(max = 100) String model,
        @Size(max = 100) String serialNumber,
        @Size(max = 150) String location,
        Long assignedUserId,
        LocalDate purchaseDate,
        LocalDate warrantyExpiresOn,
        @Size(max = 2000) String notes) {
}
