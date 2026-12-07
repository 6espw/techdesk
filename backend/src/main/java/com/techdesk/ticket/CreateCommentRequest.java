package com.techdesk.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/tickets/{id}/comments}. {@code "internal": true} creates a note that
 * only staff can see; regular users cannot create internal notes. The field is optional.
 */
public record CreateCommentRequest(@NotBlank @Size(max = 10000) String body, Boolean internal) {

    /** A missing {@code internal} field means a public comment. */
    public boolean isInternalNote() {
        return Boolean.TRUE.equals(internal);
    }
}
