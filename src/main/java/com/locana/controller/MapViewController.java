package com.locana.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class MapViewController {

    @GetMapping("/")
    public String home() {
        return "landing";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    @GetMapping("/dashboard")
    public String dashboard() {
        return "dashboard";
    }

    @GetMapping("/account")
    public String account() {
        return "account";
    }

     @GetMapping("/system")
    public String system() {
        return "system";
    }

    @GetMapping("/privacy")
    public String privacy() {
        return "privacy";
    }

    /** Halaman peta: menampilkan lokasi semua owner yang sedang aktif boleh kita pantau. */
    @GetMapping("/map")
    public String map() {
        return "map";
    }
}
