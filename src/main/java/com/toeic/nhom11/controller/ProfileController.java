package com.toeic.nhom11.controller;

import com.toeic.nhom11.service.ProfileService;
import java.security.Principal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Controller
public class ProfileController {
    private final ProfileService service;
    public ProfileController(ProfileService service){this.service=service;}
    private String email(Principal principal){if(principal==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);return principal.getName();}
    @GetMapping("/profile") public String profile(Principal p,Model m){
        m.addAttribute("activePage","profile");m.addAttribute("pageTitle","Hồ sơ cá nhân");
        try{m.addAttribute("profile",service.profile(email(p)));}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
        return "account/profile";
    }
    @GetMapping("/history") public String history(Principal p,Model m){
        m.addAttribute("activePage","history");m.addAttribute("pageTitle","Lịch sử học tập");
        try{m.addAttribute("activities",service.history(email(p)));}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
        return "account/history";
    }
    @PostMapping("/profile") public String update(Principal p,@RequestParam String fullName,@RequestParam(defaultValue="") String phone,@RequestParam(required=false) Integer target,RedirectAttributes f){
        try{service.update(email(p),fullName,phone,target);f.addFlashAttribute("successMessage","Đã lưu hồ sơ.");}catch(IllegalArgumentException e){f.addFlashAttribute("errorMessage",e.getMessage());}
        return "redirect:/profile";
    }
    @PostMapping("/profile/password") public String password(Principal p,@RequestParam String currentPassword,@RequestParam String newPassword,@RequestParam String confirmPassword,HttpServletRequest request,RedirectAttributes f){
        try{service.password(email(p),currentPassword,newPassword,confirmPassword);}catch(IllegalArgumentException e){f.addFlashAttribute("errorMessage",e.getMessage());return "redirect:/profile";}
        var session=request.getSession(false);if(session!=null)session.invalidate();SecurityContextHolder.clearContext();
        return "redirect:/login?passwordChanged";
    }
}
