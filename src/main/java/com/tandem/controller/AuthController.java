package com.tandem.controller;
import com.tandem.service.RegistrationService;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.validation.BindingResult;import org.springframework.web.bind.annotation.*;
@Controller public class AuthController{
 private final RegistrationService registration;
 public AuthController(RegistrationService registration){this.registration=registration;}
 @GetMapping("/login") String login(){return "login";}
 @GetMapping("/register") String register(Model model){model.addAttribute("registration",new Registration("","","",""));return "register";}
 record Registration(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=100) String displayName,@NotBlank @Size(min=12,max=100) String password,@NotBlank @Size(max=80) String invitationCode){}
 @PostMapping("/register") String register(@Valid @ModelAttribute("registration") Registration form,BindingResult errors,Model model){
  if(errors.hasErrors())return "register";
  String error=registration.register(form.email(),form.displayName(),form.password(),form.invitationCode());
  if(error!=null){model.addAttribute("error",error);return "register";}
  return "redirect:/login?registered";
 }
}
