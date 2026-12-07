package com.techdesk.asset;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NetworkInterfaceRepository extends JpaRepository<NetworkInterface, Long> {

    Optional<NetworkInterface> findByIdAndAssetId(Long id, Long assetId);

    Optional<NetworkInterface> findByMacAddress(String macAddress);

    Optional<NetworkInterface> findByIpAddressAndIpAssignment(String ipAddress, IpAssignment ipAssignment);

    Optional<NetworkInterface> findByAssetIdAndInterfaceNameIgnoreCase(Long assetId, String interfaceName);
}
