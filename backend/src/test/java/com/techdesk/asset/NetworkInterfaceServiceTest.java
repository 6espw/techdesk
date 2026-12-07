package com.techdesk.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;

@ExtendWith(MockitoExtension.class)
class NetworkInterfaceServiceTest {

    @Mock
    private AssetRepository assetRepository;
    @Mock
    private NetworkInterfaceRepository networkInterfaceRepository;

    @InjectMocks
    private NetworkInterfaceService networkInterfaceService;

    private Asset laptop;
    private NetworkInterface serverInterface;

    @BeforeEach
    void setUp() {
        laptop = new Asset("TD-LAP-0001", "Laptop", AssetType.LAPTOP, AssetStatus.IN_USE);
        ReflectionTestUtils.setField(laptop, "id", 1L);

        Asset server = new Asset("TD-SRV-0001", "Server", AssetType.SERVER, AssetStatus.IN_USE);
        ReflectionTestUtils.setField(server, "id", 2L);
        serverInterface = new NetworkInterface(server);
        ReflectionTestUtils.setField(serverInterface, "id", 20L);
    }

    @Test
    void newInterfaceIsSavedWithNormalisedMacAddress() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));
        when(networkInterfaceRepository.findByMacAddress("02:1A:2B:3C:4D:5E")).thenReturn(Optional.empty());
        when(networkInterfaceRepository.findByIpAddressAndIpAssignment("10.20.30.5", IpAssignment.STATIC))
                .thenReturn(Optional.empty());
        when(networkInterfaceRepository.findByAssetIdAndInterfaceNameIgnoreCase(1L, "Wi-Fi")).thenReturn(Optional.empty());
        when(networkInterfaceRepository.save(any(NetworkInterface.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NetworkInterfaceResponse response = networkInterfaceService.addInterface(1L,
                new NetworkInterfaceRequest("Wi-Fi", "02-1a-2b-3c-4d-5e", "10.20.30.5", IpAssignment.DHCP, null));

        assertThat(response.macAddress()).isEqualTo("02:1A:2B:3C:4D:5E");
        assertThat(response.ipAddress()).isEqualTo("10.20.30.5");
    }

    @Test
    void duplicateMacAddressIsRejected() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));
        when(networkInterfaceRepository.findByMacAddress("02:1A:2B:3C:4D:10")).thenReturn(Optional.of(serverInterface));

        assertThatThrownBy(() -> networkInterfaceService.addInterface(1L,
                new NetworkInterfaceRequest("eth0", "02:1A:2B:3C:4D:10", null, IpAssignment.DHCP, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("TD-SRV-0001");
        verify(networkInterfaceRepository, never()).save(any());
    }

    @Test
    void addressAlreadyStaticallyAssignedElsewhereIsAConflict() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));
        when(networkInterfaceRepository.findByMacAddress("02:1A:2B:3C:4D:01")).thenReturn(Optional.empty());
        when(networkInterfaceRepository.findByIpAddressAndIpAssignment("10.20.0.10", IpAssignment.STATIC))
                .thenReturn(Optional.of(serverInterface));

        assertThatThrownBy(() -> networkInterfaceService.addInterface(1L,
                new NetworkInterfaceRequest("eth0", "02:1A:2B:3C:4D:01", "10.20.0.10", IpAssignment.STATIC, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("IP address conflict");
    }

    @Test
    void staticAssignmentRequiresIpAddress() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));

        assertThatThrownBy(() -> networkInterfaceService.addInterface(1L,
                new NetworkInterfaceRequest("eth0", "02:1A:2B:3C:4D:01", " ", IpAssignment.STATIC, null)))
                .isInstanceOf(BusinessRuleException.class);
    }
}
