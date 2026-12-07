package com.techdesk.search;

import java.util.List;

import com.techdesk.asset.AssetResponse;
import com.techdesk.asset.AssetStatus;
import com.techdesk.asset.AssetType;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketResponse;
import com.techdesk.ticket.TicketStatus;
import com.techdesk.user.Role;
import com.techdesk.user.UserResponse;

/** Search results grouped by type; each group has at most a few entries. */
public record SearchResponse(String query, List<TicketHit> tickets, List<AssetHit> assets, List<UserHit> users) {

    public record TicketHit(Long id, String title, TicketStatus status, TicketPriority priority) {
        static TicketHit from(TicketResponse ticket) {
            return new TicketHit(ticket.id(), ticket.title(), ticket.status(), ticket.priority());
        }
    }

    /** {@code networkMatch} is the IP, MAC or hostname that matched the query, if any. */
    public record AssetHit(Long id, String assetTag, String name, AssetType assetType, AssetStatus status,
                           String networkMatch) {
        static AssetHit from(AssetResponse asset, String networkMatch) {
            return new AssetHit(asset.id(), asset.assetTag(), asset.name(), asset.assetType(), asset.status(), networkMatch);
        }
    }

    public record UserHit(Long id, String fullName, String email, Role role, boolean active) {
        static UserHit from(UserResponse user) {
            return new UserHit(user.id(), user.fullName(), user.email(), user.role(), user.active());
        }
    }
}
