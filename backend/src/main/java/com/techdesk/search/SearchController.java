package com.techdesk.search;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.auth.AuthenticatedUser;

/** {@code GET /api/search?q=...}: tickets, assets and (for administrators) users. */
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public SearchResponse search(@RequestParam(name = "q", defaultValue = "") String query,
                                 @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return searchService.search(query, currentUser);
    }
}
