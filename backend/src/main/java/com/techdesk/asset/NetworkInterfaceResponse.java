package com.techdesk.asset;

public record NetworkInterfaceResponse(
        Long id,
        String interfaceName,
        String macAddress,
        String ipAddress,
        IpAssignment ipAssignment,
        String hostname) {

    public static NetworkInterfaceResponse from(NetworkInterface networkInterface) {
        return new NetworkInterfaceResponse(
                networkInterface.getId(),
                networkInterface.getInterfaceName(),
                networkInterface.getMacAddress(),
                networkInterface.getIpAddress(),
                networkInterface.getIpAssignment(),
                networkInterface.getHostname());
    }
}
