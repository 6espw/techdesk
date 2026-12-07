package com.techdesk.asset;

/**
 * Optional query parameters of {@code GET /api/assets}. {@code search} matches asset tag,
 * name, serial number, and the IP address, MAC address or hostname of any interface.
 */
public record AssetFilter(AssetType type, AssetStatus status, Long assignedUserId, String search) {
}
