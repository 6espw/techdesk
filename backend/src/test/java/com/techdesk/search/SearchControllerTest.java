package com.techdesk.search;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.user.Role;

@WebMvcTest(SearchController.class)
@Import(SecurityConfig.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchService searchService;

    @Test
    void anonymousSearchIsRejected() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "printer")).andExpect(status().isUnauthorized());
        verifyNoInteractions(searchService);
    }

    @Test
    void searchReturnsGroupedResults() throws Exception {
        when(searchService.search(eq("printer"), any())).thenReturn(new SearchResponse("printer",
                List.of(new SearchResponse.TicketHit(1L, "Printer jam", null, null)), List.of(), List.of()));

        mockMvc.perform(get("/api/search").param("q", "printer").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets[0].title").value("Printer jam"))
                .andExpect(jsonPath("$.users").isEmpty());
    }
}
