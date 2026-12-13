package com.example.orderservice.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

    @GetMapping("/public/health")
    public String health() {
        return "Order service is running";
    }

    @GetMapping("/orders")
    public List<String> getOrders() {
        return List.of("Order-101", "Order-102", "Order-103");
    }

    @DeleteMapping("/orders/{id}")
    public String deleteOrder(@PathVariable long id) {
        return "Order " + id + " deleted";
    }

    @GetMapping("/profile")
    public Map<String, Object> profile(@AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        Object roles = realmAccess == null ? List.of() : realmAccess.getOrDefault("roles", List.of());
        return Map.of(
                "userId", jwt.getSubject(),
                "username", jwt.getClaimAsString("preferred_username"),
                "roles", roles);
    }
}
