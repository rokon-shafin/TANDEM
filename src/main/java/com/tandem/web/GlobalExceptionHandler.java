package com.tandem.web;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.validation.BindException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.NoSuchElementException;
import java.time.DateTimeException;

@ControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final UserAccountRepository users;

    public GlobalExceptionHandler(UserAccountRepository users) {
        this.users = users;
    }

    @ExceptionHandler(UserFacingException.class)
    public String userFacing(UserFacingException ex, Model model, HttpServletResponse response) {
        return render(HttpStatus.BAD_REQUEST, "Request could not be completed", ex.getMessage(), model, response);
    }
    @ExceptionHandler(AccessDeniedException.class)
    public String forbidden(AccessDeniedException ex, Model model, HttpServletResponse response) {
        return render(HttpStatus.FORBIDDEN, "Access denied", "You do not have permission to perform that action.", model, response);
    }

    @ExceptionHandler(FeatureAccessDeniedException.class)
    public String featureForbidden(FeatureAccessDeniedException ex, Model model, HttpServletResponse response) {
        return render(HttpStatus.FORBIDDEN, "Feature unavailable", ex.getMessage(), model, response);
    }

    @ExceptionHandler({NoSuchElementException.class, NoResourceFoundException.class})
    public String notFound(Exception ex, Model model, HttpServletResponse response) {
        return render(HttpStatus.NOT_FOUND, "Record not found", "The requested record could not be found.", model, response);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, DateTimeException.class,
            ConstraintViolationException.class, MethodArgumentTypeMismatchException.class,
            MethodArgumentNotValidException.class, BindException.class})
    public String invalidRequest(Exception ex, Model model, HttpServletResponse response) {
        log.warn("Rejected invalid request", ex);
        return render(HttpStatus.BAD_REQUEST, "Request could not be completed", "Check the submitted values and try again.", model, response);
    }

    private String render(HttpStatus status, String title, String message, Model model, HttpServletResponse response) {
        response.setStatus(status.value());
        model.addAttribute("errorTitle", title);
        model.addAttribute("errorMessage", message);
        model.addAttribute("statusCode", status.value());
        addCurrentUser(model);
        return "error";
    }

    /**
     * {@code @ModelAttribute} advice does not run for {@code @ExceptionHandler} methods, so the
     * shared navigation fragment would otherwise render without account details on the error
     * page. Resolve the signed-in member here so the error page keeps the normal web layout.
     */
    private void addCurrentUser(Model model) {
        if (users == null) return;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) return;
        String name = authentication.getName();
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) return;
        users.findByEmailIgnoreCase(name)
                .filter(UserAccount::isActive)
                .ifPresent(user -> model.addAttribute("currentUser", user));
    }
}
