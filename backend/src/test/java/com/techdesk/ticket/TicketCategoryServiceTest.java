package com.techdesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.techdesk.common.ConflictException;

@ExtendWith(MockitoExtension.class)
class TicketCategoryServiceTest {

    @Mock
    private TicketCategoryRepository categoryRepository;

    @InjectMocks
    private TicketCategoryService categoryService;

    @Test
    void duplicateNameIsRejected() {
        TicketCategory existing = new TicketCategory("Network", null);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(categoryRepository.findByNameIgnoreCase("network")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> categoryService.createCategory(new TicketCategoryRequest("network", null, null)))
                .isInstanceOf(ConflictException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void newCategoryIsActiveByDefault() {
        when(categoryRepository.findByNameIgnoreCase("Telephony")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(TicketCategory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketCategoryResponse response =
                categoryService.createCategory(new TicketCategoryRequest(" Telephony ", "  ", null));

        assertThat(response.name()).isEqualTo("Telephony");
        assertThat(response.description()).isNull();
        assertThat(response.active()).isTrue();
    }
}
