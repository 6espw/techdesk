package com.techdesk.ticket;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.user.Role;

@WebMvcTest(TicketCategoryController.class)
@Import(SecurityConfig.class)
class TicketCategoryControllerTest {

    private static final String BODY = "{\"name\": \"Telephony\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketCategoryService categoryService;

    @Test
    void everyLoggedInUserCanListCategories() throws Exception {
        when(categoryService.findCategories()).thenReturn(List.of(new TicketCategoryResponse(1L, "Network", null, true)));

        mockMvc.perform(get("/api/categories").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Network"));
    }

    @Test
    void technicianCannotCreateCategory() throws Exception {
        mockMvc.perform(post("/api/categories").with(csrf()).with(user(TestUsers.principal(20L, Role.TECHNICIAN)))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorCanCreateCategory() throws Exception {
        when(categoryService.createCategory(any())).thenReturn(new TicketCategoryResponse(7L, "Telephony", null, true));

        mockMvc.perform(post("/api/categories").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7));
    }
}
