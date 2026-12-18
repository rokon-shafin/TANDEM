package com.tandem.controller;
import com.tandem.service.RegistrationService;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.validation.BindingResult;import org.springframework.web.bind.annotation.*;
@Controller public class AuthController{
 private final RegistrationService registration;private final com.tandem.security.RegistrationRateLimiter limiter;
 public AuthController(RegistrationService registration,com.tandem.security.RegistrationRateLimiter limiter){this.registration=registration;this.limiter=limiter;}
 @GetMapping("/login") String login(){return "login";}
 @GetMapping("/register") String register(Model model){model.addAttribute("registration",new Registration("","","",""));return "register";}
 record Registration(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=100) String displayName,@NotBlank @Size(min=12,max=72) String password,@NotBlank @Size(max=80) String invitationCode){}
 @PostMapping("/register") String register(@Valid @ModelAttribute("registration") Registration form,BindingResult errors,Model model,jakarta.servlet.http.HttpServletRequest request){
  String ip=request.getRemoteAddr(); if(limiter.blocked(ip,form.email())){model.addAttribute("error","Too many registration attempts. Try again in 15 minutes.");return "register";} limiter.record(ip,form.email());
  if(errors.hasErrors())return "register";
  String error=registration.register(form.email(),form.displayName(),form.password(),form.invitationCode());
  if(error!=null){model.addAttribute("error",error);return "register";}
  return "redirect:/login?registered";
 }
}
