package com.brickback.controllers.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestController {

    @GetMapping("/test_path")
    String getTestResource() {
        return "this test resource is authorized";
    }
}
