package com.techdesk.ticket;

/** Kinds of entries in a ticket's activity history. */
public enum ActivityType {
    CREATED,
    STATUS_CHANGED,
    PRIORITY_CHANGED,
    ASSIGNED,
    UNASSIGNED,
    CATEGORY_CHANGED,
    ASSET_LINKED,
    COMMENT_ADDED
}
