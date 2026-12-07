package com.techdesk.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.techdesk.TestUsers;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.user.Role;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    @Mock
    private AssetRepository assetRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TicketRepository ticketRepository;

    @InjectMocks
    private AssetService assetService;

    private Asset laptop;

    @BeforeEach
    void setUp() {
        laptop = new Asset("TD-LAP-0001", "Laptop", AssetType.LAPTOP, AssetStatus.IN_USE);
        ReflectionTestUtils.setField(laptop, "id", 1L);
        laptop.setAssignedUser(TestUsers.user(10L, Role.USER));
    }

    @Test
    void userCanSeeOwnAsset() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));

        assertThat(assetService.getAsset(1L, TestUsers.principal(10L, Role.USER)).assetTag()).isEqualTo("TD-LAP-0001");
    }

    @Test
    void userGets404ForAssetOfSomeoneElse() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));

        assertThatThrownBy(() -> assetService.getAsset(1L, TestUsers.principal(11L, Role.USER)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void assetWithTicketsCannotBeDeleted() {
        when(assetRepository.findById(1L)).thenReturn(Optional.of(laptop));
        when(ticketRepository.existsByAssetId(1L)).thenReturn(true);

        assertThatThrownBy(() -> assetService.deleteAsset(1L)).isInstanceOf(ConflictException.class);
        verify(assetRepository, never()).delete(any(Asset.class));
    }

    @Test
    void duplicateAssetTagIsRejected() {
        when(assetRepository.findByAssetTag("TD-LAP-0001")).thenReturn(Optional.of(laptop));

        assertThatThrownBy(() -> assetService.createAsset(request("td-lap-0001", null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void warrantyCannotEndBeforePurchase() {
        when(assetRepository.findByAssetTag("TD-LAP-0009")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> assetService.createAsset(
                request("TD-LAP-0009", LocalDate.of(2026, 1, 1), LocalDate.of(2025, 1, 1))))
                .isInstanceOf(BusinessRuleException.class);
    }

    private static AssetRequest request(String tag, LocalDate purchased, LocalDate warrantyEnd) {
        return new AssetRequest(tag, "Laptop", AssetType.LAPTOP, AssetStatus.IN_STOCK,
                null, null, null, null, null, purchased, warrantyEnd, null);
    }
}
