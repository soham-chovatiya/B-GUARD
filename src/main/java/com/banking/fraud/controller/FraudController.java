package com.banking.fraud.controller;

import com.banking.fraud.entity.FraudAlert;
import com.banking.fraud.service.FraudDetectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/fraud")
@RequiredArgsConstructor
public class FraudController {

    private final FraudDetectionService fraudDetectionService;

    @GetMapping("/alerts")
    public ResponseEntity<List<FraudAlert>> getAllAlerts() {
        return ResponseEntity.ok(fraudDetectionService.getAllAlerts());
    }

    @GetMapping("/alerts/{accountNumber}")
    public ResponseEntity<List<FraudAlert>> getAlertsByAccount(@PathVariable String accountNumber) {
        return ResponseEntity.ok(fraudDetectionService.getAlertsByAccount(accountNumber));
    }
}
