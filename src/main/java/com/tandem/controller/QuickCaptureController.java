package com.tandem.controller;
import com.tandem.model.*;import com.tandem.repository.UserAccountRepository;import com.tandem.service.QuickCaptureService;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.web.bind.annotation.*;
@Controller @RequestMapping("/capture") public class QuickCaptureController{
 private final QuickCaptureService service;private final UserAccountRepository users;public QuickCaptureController(QuickCaptureService service,UserAccountRepository users){this.service=service;this.users=users;}
 @GetMapping String page(Authentication auth,Model model){model.addAttribute("items",service.list(actor(auth)));model.addAttribute("types",QuickCaptureItem.Type.values());return "capture";}
 @PostMapping String capture(Authentication auth,@RequestParam QuickCaptureItem.Type type,@RequestParam String title,@RequestParam(required=false) String details){service.capture(actor(auth),type,title,details);return "redirect:/capture?saved";}
 @PostMapping("/{id}/convert") String convert(@PathVariable Long id,@RequestParam String target,Authentication auth){Long converted=service.convert(id,target,actor(auth));return switch(target){case "TASK"->"redirect:/tasks/"+converted;case "GOAL"->"redirect:/goals";case "JOURNAL"->"redirect:/journal";case "LEARNING"->"redirect:/learn";case "KNOWLEDGE"->"redirect:/knowledge";default->"redirect:/capture";};}
 private UserAccount actor(Authentication auth){return users.findByEmailIgnoreCase(auth.getName()).orElseThrow();}
}
