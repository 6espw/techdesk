package com.techdesk.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.techdesk.asset.AssetFilter;
import com.techdesk.asset.AssetResponse;
import com.techdesk.asset.AssetService;
import com.techdesk.asset.NetworkInterfaceResponse;
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.search.SearchResponse.AssetHit;
import com.techdesk.search.SearchResponse.TicketHit;
import com.techdesk.search.SearchResponse.UserHit;
import com.techdesk.ticket.TicketFilter;
import com.techdesk.ticket.TicketResponse;
import com.techdesk.ticket.TicketService;
import com.techdesk.user.Role;
import com.techdesk.user.UserService;

/**
 * Global search (command palette). It only calls the existing list services, so every result
 * passes the same visibility rules as the normal pages:
 * <ul>
 *   <li>tickets: staff see all, users only their own;</li>
 *   <li>assets (incl. IP, MAC and hostname): staff see all, users only their assigned devices;</li>
 *   <li>users: administrators only.</li>
 * </ul>
 */
@Service
public class SearchService {

    static final int LIMIT = 5;
    private static final int MAX_QUERY_LENGTH = 100;
    private static final Pattern TICKET_NUMBER = Pattern.compile("#?(\\d{1,9})");

    private final TicketService ticketService;
    private final AssetService assetService;
    private final UserService userService;

    public SearchService(TicketService ticketService, AssetService assetService, UserService userService) {
        this.ticketService = ticketService;
        this.assetService = assetService;
        this.userService = userService;
    }

    public SearchResponse search(String rawQuery, AuthenticatedUser currentUser) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.length() > MAX_QUERY_LENGTH) {
            query = query.substring(0, MAX_QUERY_LENGTH);
        }
        Matcher ticketNumber = TICKET_NUMBER.matcher(query);
        boolean isTicketNumber = ticketNumber.matches();
        if (query.length() < 2 && !isTicketNumber) {
            return new SearchResponse(query, List.of(), List.of(), List.of());
        }

        List<TicketHit> tickets = new ArrayList<>();
        if (isTicketNumber) {
            try {
                tickets.add(TicketHit.from(ticketService.getTicket(Long.valueOf(ticketNumber.group(1)), currentUser)));
            } catch (ResourceNotFoundException e) {
                // Not found or not visible for this user: simply no direct hit.
            }
        }
        TicketFilter ticketFilter = TicketFilter.search(query);
        for (TicketResponse ticket : ticketService.findTickets(ticketFilter,
                PageRequest.of(0, LIMIT, Sort.by(Sort.Direction.DESC, "updatedAt")), currentUser).content()) {
            if (tickets.size() < LIMIT && tickets.stream().noneMatch(hit -> hit.id().equals(ticket.id()))) {
                tickets.add(TicketHit.from(ticket));
            }
        }

        String lowerQuery = query.toLowerCase(Locale.ROOT);
        List<AssetHit> assets = assetService.findAssets(new AssetFilter(null, null, null, query),
                        PageRequest.of(0, LIMIT, Sort.by("assetTag")), currentUser).content().stream()
                .map(asset -> AssetHit.from(asset, matchingNetwork(asset, lowerQuery)))
                .toList();

        List<UserHit> users = currentUser.getRole() == Role.ADMIN
                ? userService.findUsers(query, null, null, PageRequest.of(0, LIMIT, Sort.by("fullName"))).content()
                        .stream().map(UserHit::from).toList()
                : List.of();

        return new SearchResponse(query, tickets, assets, users);
    }

    /** The IP address, MAC address or hostname that matched, so the result can show why it was found. */
    private static String matchingNetwork(AssetResponse asset, String lowerQuery) {
        for (NetworkInterfaceResponse nic : asset.networkInterfaces()) {
            for (String value : new String[] {nic.ipAddress(), nic.macAddress(), nic.hostname()}) {
                if (value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                    return value;
                }
            }
        }
        return null;
    }
}
