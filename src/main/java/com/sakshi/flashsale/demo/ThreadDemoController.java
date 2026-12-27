package com.sakshi.flashsale.demo;

import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Dev-only endpoints for the virtual-thread experiment; they don't exist in prod
@Profile("dev")
@RestController
@RequestMapping(path = "/api/v1/demo")
public class ThreadDemoController {

    private final JdbcTemplate jdbcTemplate;

    public ThreadDemoController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Waits like a slow downstream HTTP call, without touching the database
    @GetMapping(path = "/slow")
    public Map<String, String> slowCall(@RequestParam(defaultValue = "200") long ms) throws InterruptedException {
        Thread.sleep(ms);
        return Map.of("thread", Thread.currentThread().toString());
    }

    // Waits inside the database: each request holds one of Hikari's 10 connections for the whole wait
    @GetMapping(path = "/slow-db")
    public Map<String, String> slowDatabaseCall(@RequestParam(defaultValue = "200") long ms) {
        jdbcTemplate.queryForObject("select pg_sleep(?)", Object.class, ms / 1000.0);
        return Map.of("thread", Thread.currentThread().toString());
    }
}