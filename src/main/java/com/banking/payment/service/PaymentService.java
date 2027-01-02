package com.banking.payment.service;

import com.banking.account.entity.Account;
import com.banking.account.entity.AccountStatus;
import com.banking.account.service.AccountService;
import com.banking.common.BadRequestException;
import com.banking.common.ResourceNotFoundException;
import com.banking.notification.service.NotificationService;
import com.banking.payment.dto.CreatePaymentRequest;
import com.banking.payment.dto.PaymentResponse;
import com.banking.payment.entity.Payment;
import com.banking.payment.entity.PaymentStatus;
import com.banking.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Simple payment service designed for easy Postman testing (no Razorpay keys required).
 * Flow:
 * 1. POST /api/v1/payments               -> creates payment order (status: CREATED)
 * 2. POST /api/v1/payments/{id}/complete -> simulates successful payment & credits account
 * 3. POST /api/v1/payments/{id}/fail     -> simulates failed payment
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final AccountService accountService;
    private final NotificationService notificationService;

    public PaymentResponse createPayment(CreatePaymentRequest request) {
        Account account = accountService.findAccountEntity(request.getAccountNumber());
        if (account.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BadRequestException("Account is not active: " + request.getAccountNumber());
        }

        Payment payment = new Payment();
        payment.setOrderId("ORDER_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        payment.setAccountNumber(request.getAccountNumber());
        payment.setAmount(request.getAmount());
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.CREATED);
        payment.setDescription(request.getDescription());

        Payment saved = paymentRepository.save(payment);
        log.info("Payment order created: {} for account: {}", saved.getOrderId(), saved.getAccountNumber());

        return mapToResponse(saved);
    }

    @Transactional
    public PaymentResponse completePayment(String paymentId) {
        Payment payment = findPaymentEntity(paymentId);

        if (payment.getStatus() != PaymentStatus.CREATED && payment.getStatus() != PaymentStatus.PENDING) {
            throw new BadRequestException("Payment cannot be completed from status: " + payment.getStatus());
        }

        String refId = "PAY_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        payment.setPaymentReferenceId(refId);
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setUpdatedAt(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);

        // Credit the user's account balance directly
        accountService.creditBalance(saved.getAccountNumber(), saved.getAmount());
        notificationService.sendPaymentCompleted(saved.getAccountNumber(), saved.getAmount(), refId);

        return mapToResponse(saved);
    }

    public PaymentResponse failPayment(String paymentId, String reason) {
        Payment payment = findPaymentEntity(paymentId);

        if (payment.getStatus() != PaymentStatus.CREATED && payment.getStatus() != PaymentStatus.PENDING) {
            throw new BadRequestException("Payment cannot be marked failed from status: " + payment.getStatus());
        }

        String failureReason = (reason == null || reason.isBlank()) ? "Payment failed by user/bank" : reason;
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(failureReason);
        payment.setUpdatedAt(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);

        notificationService.sendPaymentFailed(saved.getAccountNumber(), saved.getAmount(), failureReason);

        return mapToResponse(saved);
    }

    public PaymentResponse getPayment(String paymentId) {
        return mapToResponse(findPaymentEntity(paymentId));
    }

    public List<PaymentResponse> getPaymentsByAccount(String accountNumber) {
        return paymentRepository.findByAccountNumberOrderByCreatedAtDesc(accountNumber)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private Payment findPaymentEntity(String paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
    }

    private PaymentResponse mapToResponse(Payment payment) {
        PaymentResponse response = new PaymentResponse();
        response.setPaymentId(payment.getId());
        response.setOrderId(payment.getOrderId());
        response.setPaymentReferenceId(payment.getPaymentReferenceId());
        response.setAccountNumber(payment.getAccountNumber());
        response.setAmount(payment.getAmount());
        response.setCurrency(payment.getCurrency());
        response.setStatus(payment.getStatus());
        response.setDescription(payment.getDescription());
        response.setFailureReason(payment.getFailureReason());
        response.setCreatedAt(payment.getCreatedAt());
        response.setUpdatedAt(payment.getUpdatedAt());
        return response;
    }
}
