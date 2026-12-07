package com.techdesk.asset;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.techdesk.user.UserSummary;

public record AssetResponse(
        Long id,
        String assetTag,
        String name,
        AssetType assetType,
        AssetStatus status,
        String manufacturer,
        String model,
        String serialNumber,
        String location,
        UserSummary assignedUser,
        LocalDate purchaseDate,
        LocalDate warrantyExpiresOn,
        String notes,
        List<NetworkInterfaceResponse> networkInterfaces,
        Long version,
        Instant createdAt,
        Instant updatedAt) {

    public static AssetResponse from(Asset asset) {
        return new AssetResponse(
                asset.getId(),
                asset.getAssetTag(),
                asset.getName(),
                asset.getAssetType(),
                asset.getStatus(),
                asset.getManufacturer(),
                asset.getModel(),
                asset.getSerialNumber(),
                asset.getLocation(),
                UserSummary.from(asset.getAssignedUser()),
                asset.getPurchaseDate(),
                asset.getWarrantyExpiresOn(),
                asset.getNotes(),
                asset.getNetworkInterfaces().stream().map(NetworkInterfaceResponse::from).toList(),
                asset.getVersion(),
                asset.getCreatedAt(),
                asset.getUpdatedAt());
    }
}
