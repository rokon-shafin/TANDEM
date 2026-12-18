package com.tandem.controller;
import com.tandem.security.PasswordPolicy;import com.tandem.security.RegistrationRateLimiter;import com.tandem.service.RegistrationService;import jakarta.servlet.http.HttpServletRequest;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.validation.BindingResult;import org.springframework.web.bind.annotation.*;
@Controller public class AuthController{
 private final RegistrationService registration;
 private final RegistrationRateLimiter registrationLimiter;
 public AuthController(RegistrationService registration,RegistrationRateLimiter registrationLimiter){this.registration=registration;this.registrationLimiter=registrationLimiter;}
 @GetMapping("/login") String login(){return "login";}
 @GetMapping("/register") String register(Model model){model.addAttribute("registration",new Registration("","","",""));return "register";}
 record Registration(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=100) String displayName,@NotBlank @Size(max=100) String password,@NotBlank @Size(max=80) String invitationCode){
  @AssertTrue(message="Password must be between 12 and 72 UTF-8 bytes.") public boolean isPasswordWithinBcryptLimits(){return PasswordPolicy.isValid(password);}
 }
 @PostMapping("/register") String register(@Valid @ModelAttribute("registration") Registration form,BindingResult errors,Model model,HttpServletRequest request){
  String email=form.email();String ip=request.getRemoteAddr();
  if(registrationLimiter.isBlocked(email,ip)){model.addAttribute("error",RegistrationService.GENERIC_FAILURE);return "register";}
  if(errors.hasErrors()){registrationLimiter.failed(email,ip);return "register";}
  String error=registration.register(form.email(),form.displayName(),form.password(),form.invitationCode());
  if(error!=null){registrationLimiter.failed(email,ip);model.addAttribute("error",error);return "register";}
  registrationLimiter.succeeded(email,ip);
  return "redirect:/login?registered";
 }
}
