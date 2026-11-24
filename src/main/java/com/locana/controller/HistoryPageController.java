package com.locana.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HistoryPageController {

    @GetMapping("/history")
    public String history() {
        return "history";
    }
}