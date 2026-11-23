package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

@ControllerAdvice
public class CurrentUserModelAdvice {
    private final UserAccountRepository users;
    public CurrentUserModelAdvice(UserAccountRepository users){this.users=users;}
    @ModelAttribute void addCurrentUser(Model model,Authentication authentication){if(authentication!=null&&authentication.isAuthenticated()&&users!=null){UserAccount user=users.findByEmailIgnoreCase(authentication.getName()).orElse(null);if(user!=null)model.addAttribute("currentUser",user);}}
}
