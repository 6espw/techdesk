package com.techdesk.ticket;

public record TicketCategoryResponse(Long id, String name, String description, boolean active) {

    public static TicketCategoryResponse from(TicketCategory category) {
        return new TicketCategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.isActive());
    }
}
