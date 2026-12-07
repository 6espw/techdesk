package com.techdesk.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.techdesk.TestUsers;
import com.techdesk.asset.AssetResponse;
import com.techdesk.asset.AssetService;
import com.techdesk.asset.AssetStatus;
import com.techdesk.asset.AssetType;
import com.techdesk.asset.IpAssignment;
import com.techdesk.asset.NetworkInterfaceResponse;
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.ticket.TicketService;
import com.techdesk.user.Role;
import com.techdesk.user.UserResponse;
import com.techdesk.user.UserService;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private TicketService ticketService;

    @Mock
    private AssetService assetService;

    @Mock
    private UserService userService;

    @InjectMocks
    private SearchService searchService;

    private static <T> PageResponse<T> page(List<T> content) {
        return new PageResponse<>(content, 0, 5, content.size(), 1);
    }

    @Test
    void tooShortQueryDoesNotSearch() {
        SearchResponse response = searchService.search(" a ", TestUsers.principal(1L, Role.ADMIN));

        assertThat(response.tickets()).isEmpty();
        verifyNoInteractions(ticketService, assetService, userService);
    }

    @Test
    void regularUsersNeverGetUserResults() {
        AuthenticatedUser regularUser = TestUsers.principal(10L, Role.USER);
        when(ticketService.findTickets(any(), any(), eq(regularUser))).thenReturn(page(List.of()));
        when(assetService.findAssets(any(), any(), eq(regularUser))).thenReturn(page(List.of()));

        SearchResponse response = searchService.search("printer", regularUser);

        assertThat(response.users()).isEmpty();
        verifyNoInteractions(userService);
    }

    @Test
    void administratorsAlsoFindUsers() {
        AuthenticatedUser admin = TestUsers.principal(1L, Role.ADMIN);
        when(ticketService.findTickets(any(), any(), eq(admin))).thenReturn(page(List.of()));
        when(assetService.findAssets(any(), any(), eq(admin))).thenReturn(page(List.of()));
        when(userService.findUsers(eq("riley"), any(), any(), any())).thenReturn(page(List.of(new UserResponse(
                5L, "riley@example.com", "Riley Chen", Role.USER, null, true, Instant.now(), Instant.now()))));

        assertThat(searchService.search("riley", admin).users()).extracting(SearchResponse.UserHit::fullName)
                .containsExactly("Riley Chen");
    }

    @Test
    void invisibleTicketNumberIsSilentlyIgnored() {
        AuthenticatedUser regularUser = TestUsers.principal(10L, Role.USER);
        when(ticketService.getTicket(2L, regularUser)).thenThrow(new ResourceNotFoundException("Ticket", 2L));
        when(ticketService.findTickets(any(), any(), eq(regularUser))).thenReturn(page(List.of()));
        when(assetService.findAssets(any(), any(), eq(regularUser))).thenReturn(page(List.of()));

        assertThat(searchService.search("#2", regularUser).tickets()).isEmpty();
        verify(ticketService).getTicket(2L, regularUser);
    }

    @Test
    void assetHitShowsMatchingIpAddress() {
        AuthenticatedUser admin = TestUsers.principal(1L, Role.TECHNICIAN);
        AssetResponse server = new AssetResponse(4L, "TD-SRV-0001", "File server", AssetType.SERVER, AssetStatus.IN_USE,
                null, null, null, null, null, null, null, null,
                List.of(new NetworkInterfaceResponse(1L, "eth0", "02:1A:2B:3C:4D:10", "10.20.0.10", IpAssignment.STATIC, "fs01")),
                0L, Instant.now(), Instant.now());
        when(ticketService.findTickets(any(), any(), eq(admin))).thenReturn(page(List.of()));
        when(assetService.findAssets(any(), any(), eq(admin))).thenReturn(page(List.of(server)));

        SearchResponse response = searchService.search("10.20.0", admin);

        assertThat(response.assets().getFirst().networkMatch()).isEqualTo("10.20.0.10");
        verifyNoInteractions(userService);
    }
}
