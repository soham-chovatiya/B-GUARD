package com.banking.notification.service;

import com.banking.notification.entity.Notification;
import com.banking.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Simple notification service:
 * Saves every alert in MySQL (so you can view it in Postman) AND prints it in console logs.
 * No Kafka or Email server needed!
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public void sendOtpAlert(String accountNumber, String transactionId, BigDecimal amount,
                             String otp, String reason, long expiryMinutes) {
        String message = String.format(
                "Suspicious activity detected on transaction %s. Reason: %s. " +
                        "Amount: %s is pending verification. Your OTP is: %s (valid for %d minutes). " +
                        "If this wasn't you, do not share this OTP.",
                transactionId, reason, amount, otp, expiryMinutes
        );
        sendAlert(accountNumber, "TRANSACTION VERIFICATION REQUIRED (OTP)", message);
    }

    public void sendTransactionCompleted(String senderAccount, String receiverAccount, BigDecimal amount) {
        sendAlert(senderAccount, "DEBIT ALERT",
                String.format("%s debited from account %s.", amount, senderAccount));

        sendAlert(receiverAccount, "CREDIT ALERT",
                String.format("%s credited to account %s.", amount, receiverAccount));
    }

    public void sendFraudAlert(String accountNumber, String reason) {
        String message = String.format(
                "Your account %s has been BLOCKED due to suspicious activity. Reason: %s. " +
                        "Please contact the bank to unblock your account.",
                accountNumber, reason
        );
        sendAlert(accountNumber, "SUSPICIOUS ACTIVITY DETECTED", message);
    }

    public void sendRefundAlert(String senderAccount, BigDecimal amount, String reason) {
        String message = String.format(
                "Your transaction of %s was cancelled. Reason: %s. %s has been refunded to account %s.",
                amount, reason, amount, senderAccount
        );
        sendAlert(senderAccount, "REFUND PROCESSED", message);
    }

    public void sendPaymentCompleted(String accountNumber, BigDecimal amount, String paymentId) {
        String message = String.format(
                "Payment of %s completed successfully and credited to your account. Payment ID: %s.",
                amount, paymentId
        );
        sendAlert(accountNumber, "PAYMENT SUCCESSFUL", message);
    }

    public void sendPaymentFailed(String accountNumber, BigDecimal amount, String reason) {
        String message = String.format(
                "Your payment of %s failed. Reason: %s. Please try again.",
                amount, reason
        );
        sendAlert(accountNumber, "PAYMENT FAILED", message);
    }

    public List<Notification> getNotificationsByAccount(String accountNumber) {
        return notificationRepository.findByAccountNumberOrderByCreatedAtDesc(accountNumber);
    }

    private void sendAlert(String accountNumber, String subject, String message) {
        Notification notification = new Notification();
        notification.setAccountNumber(accountNumber);
        notification.setSubject(subject);
        notification.setMessage(message);
        notificationRepository.save(notification);

        log.info("====================================================");
        log.info("Account : {}", accountNumber);
        log.info("Subject : {}", subject);
        log.info("Message : {}", message);
        log.info("====================================================");
    }
}
