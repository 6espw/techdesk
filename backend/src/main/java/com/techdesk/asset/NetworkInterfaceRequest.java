package com.techdesk.asset;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body for creating or updating a network interface. MAC and IP formats are checked and
 * normalised by {@link NetworkAddresses}; a STATIC assignment requires an IP address.
 */
public record NetworkInterfaceRequest(
        @NotBlank @Size(max = 50) String interfaceName,
        @NotBlank @Size(max = 17) String macAddress,
        @Size(max = 45) String ipAddress,
        @NotNull IpAssignment ipAssignment,
        @Size(max = 253) String hostname) {
}
