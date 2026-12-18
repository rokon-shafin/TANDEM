package com.tandem.controller;

import com.tandem.model.Goal;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import com.tandem.service.GoalService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoalFormRedirectTest {
    @Test
    void invalidFormRedirectsWithValuesAndValidationErrors() {
        GoalRepository goals = mock(GoalRepository.class);
        GoalService service = mock(GoalService.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        GoalController controller = new GoalController(goals, users, service,
                mock(GoalMilestoneRepository.class), mock(GoalProgressHistoryRepository.class));
        GoalController.GoalForm form = new GoalController.GoalForm("", "Draft notes", Goal.GoalType.CUSTOM,
                null, "Study", false, false);
        BindingResult errors = new BeanPropertyBindingResult(form, "form");
        errors.addError(new FieldError("form", "title", "Enter a title"));
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        assertEquals("redirect:/goals#new-goal", controller.create(form, errors, mock(Authentication.class), redirect));
        assertSame(form, redirect.getFlashAttributes().get("form"));
        assertSame(errors, redirect.getFlashAttributes().get(BindingResult.MODEL_KEY_PREFIX + "form"));
        verifyNoInteractions(service);

        UserAccount viewer = new UserAccount();
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(viewer));
        ExtendedModelMap model = new ExtendedModelMap();
        model.addAllAttributes(redirect.getFlashAttributes());
        assertEquals("goals", controller.list(model, authentication));
        assertSame(form, model.get("form"));
        assertSame(errors, model.get(BindingResult.MODEL_KEY_PREFIX + "form"));
    }
}
