package com.tandem.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SystemManagementController {
    @GetMapping("/system")
    String page() {
        return "system-management";
    }
}
