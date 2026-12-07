package com.techdesk.user;

/**
 * The three fixed roles of TechDesk. Stored as text in {@code users.role}.
 */
public enum Role {
    ADMIN,
    TECHNICIAN,
    USER;

    /** Staff members (technicians and administrators) work on tickets and assets. */
    public boolean isStaff() {
        return this == ADMIN || this == TECHNICIAN;
    }
}
