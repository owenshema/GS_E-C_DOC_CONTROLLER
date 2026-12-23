package com.company.portal.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.config.ChangeCounter;

/** Lets open pages ask cheaply whether anything changed before they reload their lists. */
@RestController
@RequestMapping("/api/changes")
public class ChangesController {

    private final ChangeCounter changeCounter;

    public ChangesController(ChangeCounter changeCounter) {
        this.changeCounter = changeCounter;
    }

    @GetMapping
    public Map<String, String> current() {
        return Map.of("version", changeCounter.version());
    }
}
