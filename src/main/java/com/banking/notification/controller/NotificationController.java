package com.banking.notification.controller;

import com.banking.notification.entity.Notification;
import com.banking.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * Handy for Postman testing:
     * View OTPs, debit/credit alerts, refund alerts, fraud alerts for an account.
     */
    @GetMapping("/account/{accountNumber}")
    public ResponseEntity<List<Notification>> getNotifications(@PathVariable String accountNumber) {
        return ResponseEntity.ok(notificationService.getNotificationsByAccount(accountNumber));
    }
}
