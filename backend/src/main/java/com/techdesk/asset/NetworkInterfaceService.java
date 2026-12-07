package com.techdesk.asset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.TextNormalizer;

/**
 * IP and MAC address management, including conflict detection:
 * <ul>
 *   <li>a MAC address belongs to exactly one interface;</li>
 *   <li>a static IP address must not be used by any other interface;</li>
 *   <li>an interface name (e.g. "eth0") is unique per asset.</li>
 * </ul>
 * The database enforces the same rules; checking here first gives clear error messages.
 */
@Service
public class NetworkInterfaceService {

    private final AssetRepository assetRepository;
    private final NetworkInterfaceRepository networkInterfaceRepository;

    public NetworkInterfaceService(AssetRepository assetRepository,
                                   NetworkInterfaceRepository networkInterfaceRepository) {
        this.assetRepository = assetRepository;
        this.networkInterfaceRepository = networkInterfaceRepository;
    }

    @Transactional
    public NetworkInterfaceResponse addInterface(Long assetId, NetworkInterfaceRequest request) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ResourceNotFoundException("Asset", assetId));
        NetworkInterface networkInterface = new NetworkInterface(asset);
        applyRequest(networkInterface, request);
        return NetworkInterfaceResponse.from(networkInterfaceRepository.save(networkInterface));
    }

    @Transactional
    public NetworkInterfaceResponse updateInterface(Long assetId, Long interfaceId, NetworkInterfaceRequest request) {
        NetworkInterface networkInterface = findInterface(assetId, interfaceId);
        applyRequest(networkInterface, request);
        return NetworkInterfaceResponse.from(networkInterface);
    }

    @Transactional
    public void deleteInterface(Long assetId, Long interfaceId) {
        networkInterfaceRepository.delete(findInterface(assetId, interfaceId));
    }

    private NetworkInterface findInterface(Long assetId, Long interfaceId) {
        return networkInterfaceRepository.findByIdAndAssetId(interfaceId, assetId)
                .orElseThrow(() -> new ResourceNotFoundException("Network interface", interfaceId));
    }

    private void applyRequest(NetworkInterface networkInterface, NetworkInterfaceRequest request) {
        Long currentId = networkInterface.getId();
        String interfaceName = request.interfaceName().trim();
        String macAddress = NetworkAddresses.normalizeMac(request.macAddress());
        String rawIp = TextNormalizer.trimToNull(request.ipAddress());
        String ipAddress = rawIp == null ? null : NetworkAddresses.normalizeIp(rawIp);

        if (request.ipAssignment() == IpAssignment.STATIC && ipAddress == null) {
            throw new BusinessRuleException("A static IP assignment requires an IP address");
        }

        networkInterfaceRepository.findByMacAddress(macAddress)
                .filter(other -> !other.getId().equals(currentId))
                .ifPresent(other -> {
                    throw new ConflictException("MAC address " + macAddress
                            + " is already used by asset " + other.getAsset().getAssetTag());
                });

        // Any address (static or DHCP) that equals another device's static address is a conflict.
        if (ipAddress != null) {
            networkInterfaceRepository.findByIpAddressAndIpAssignment(ipAddress, IpAssignment.STATIC)
                    .filter(other -> !other.getId().equals(currentId))
                    .ifPresent(other -> {
                        throw new ConflictException("IP address conflict: " + ipAddress
                                + " is statically assigned to asset " + other.getAsset().getAssetTag());
                    });
        }

        networkInterfaceRepository
                .findByAssetIdAndInterfaceNameIgnoreCase(networkInterface.getAsset().getId(), interfaceName)
                .filter(other -> !other.getId().equals(currentId))
                .ifPresent(other -> {
                    throw new ConflictException("This asset already has an interface named " + interfaceName);
                });

        networkInterface.setInterfaceName(interfaceName);
        networkInterface.setMacAddress(macAddress);
        networkInterface.setIpAddress(ipAddress);
        networkInterface.setIpAssignment(request.ipAssignment());
        networkInterface.setHostname(TextNormalizer.trimToNull(request.hostname()));
    }
}
