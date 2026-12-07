package com.techdesk.common;

import java.util.Set;
import java.util.TreeSet;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Restricts the {@code sort} request parameter to a known list of fields.
 *
 * <p>Without this check a client could sort by any entity path (for example
 * {@code requester.passwordHash}) and learn something from the resulting order.
 */
public final class SortValidator {

    private SortValidator() {
    }

    public static void requireAllowed(Pageable pageable, Set<String> allowedProperties) {
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedProperties.contains(order.getProperty())) {
                throw new BusinessRuleException("Sorting by '" + order.getProperty()
                        + "' is not supported. Allowed fields: " + new TreeSet<>(allowedProperties));
            }
        }
    }
}
