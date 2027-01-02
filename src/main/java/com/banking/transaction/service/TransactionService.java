package com.banking.transaction.service;

import com.banking.account.entity.Account;
import com.banking.account.entity.AccountStatus;
import com.banking.account.service.AccountService;
import com.banking.common.BadRequestException;
import com.banking.common.ResourceNotFoundException;
import com.banking.fraud.model.FraudCheckResult;
import com.banking.fraud.service.FraudDetectionService;
import com.banking.notification.service.NotificationService;
import com.banking.transaction.dto.TransactionResponse;
import com.banking.transaction.dto.TransferRequest;
import com.banking.transaction.entity.Transaction;
import com.banking.transaction.entity.TransactionStatus;
import com.banking.transaction.entity.TransactionType;
import com.banking.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final AccountService accountService;
    private final FraudDetectionService fraudDetectionService;
    private final NotificationService notificationService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${otp.expiry-minutes:2}")
    private long otpExpiryMinutes;

    @Transactional
    public TransactionResponse transfer(TransferRequest request) {
        String senderAcc = request.getSenderAccountNumber();
        String receiverAcc = request.getReceiverAccountNumber();
        BigDecimal amount = request.getAmount();

        if (senderAcc.equals(receiverAcc)) {
            throw new BadRequestException("Sender and receiver accounts cannot be the same");
        }

        // 1. Validate both accounts exist and are active
        Account sender = accountService.findAccountEntity(senderAcc);
        Account receiver = accountService.findAccountEntity(receiverAcc);

        if (sender.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BadRequestException("Sender account is not active: " + senderAcc);
        }
        if (receiver.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BadRequestException("Receiver account is not active: " + receiverAcc);
        }
        if (sender.getBalance().compareTo(amount) < 0) {
            throw new BadRequestException("Insufficient funds for account: " + senderAcc);
        }

        // 2. Run fraud check using sender's balance BEFORE deduction
        BigDecimal balanceBeforeDeduction = sender.getBalance();
        FraudCheckResult fraudResult = fraudDetectionService
                .checkTransaction(senderAcc, amount, balanceBeforeDeduction);

        // 3. Deduct money from sender (hold amount until clean or OTP verified)
        accountService.deductBalance(senderAcc, amount);

        // 4. Create transaction record
        Transaction transaction = new Transaction();
        transaction.setSenderAccountNumber(senderAcc);
        transaction.setReceiverAccountNumber(receiverAcc);
        transaction.setAmount(amount);
        transaction.setType(TransactionType.TRANSFER);
        transaction.setDescription(request.getDescription());
        transaction.setReferenceNumber(UUID.randomUUID().toString());
        transaction.setOtpVerified(false);

        if (fraudResult.isFraud()) {
            // Suspicious -> generate OTP, store in MySQL, wait for verification
            String otp = generateOtp();
            transaction.setStatus(TransactionStatus.PENDING_VERIFICATION);
            transaction.setFailureReason(fraudResult.getReason());
            transaction.setOtpCode(otp);
            transaction.setOtpExpiresAt(LocalDateTime.now().plusMinutes(otpExpiryMinutes));

            Transaction saved = transactionRepository.save(transaction);

            fraudDetectionService.saveFraudAlert(saved.getId(), senderAcc, amount, fraudResult.getReason());
            notificationService.sendOtpAlert(
                    senderAcc, saved.getId(), amount, otp, fraudResult.getReason(), otpExpiryMinutes);

            return mapToResponse(saved,
                    "Suspicious transaction detected. OTP sent! Check console logs or GET /api/v1/notifications/account/" + senderAcc);
        }

        // Clean -> credit receiver and complete immediately
        accountService.creditBalance(receiverAcc, amount);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(LocalDateTime.now());
        Transaction saved = transactionRepository.save(transaction);

        notificationService.sendTransactionCompleted(senderAcc, receiverAcc, amount);

        return mapToResponse(saved, "Transfer completed successfully");
    }

    @Transactional
    public TransactionResponse verifyOtp(String transactionId, String otp) {
        log.info("OTP verification request for transaction: {}", transactionId);

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));

        if (transaction.getStatus() != TransactionStatus.PENDING_VERIFICATION) {
            throw new BadRequestException(
                    "Transaction is not waiting for OTP verification. Current status: " + transaction.getStatus());
        }

        // Case 1: OTP expired -> refund sender
        if (transaction.getOtpExpiresAt() == null || LocalDateTime.now().isAfter(transaction.getOtpExpiresAt())) {
            String reason = "OTP expired - transaction cancelled and amount refunded";
            accountService.creditBalance(transaction.getSenderAccountNumber(), transaction.getAmount());

            transaction.setOtpCode(null);
            transaction.setStatus(TransactionStatus.FLAGGED);
            transaction.setFailureReason(reason);
            Transaction saved = transactionRepository.save(transaction);

            fraudDetectionService.updateAlertStatus(saved.getId(), "EXPIRED");
            notificationService.sendRefundAlert(
                    saved.getSenderAccountNumber(), saved.getAmount(), reason);

            return mapToResponse(saved, reason);
        }

        // Case 2: Wrong OTP -> block sender account and refund money
        if (!otp.equals(transaction.getOtpCode())) {
            String reason = "Wrong OTP entered - transaction cancelled, account blocked and amount refunded";
            accountService.blockAccount(transaction.getSenderAccountNumber());
            accountService.creditBalance(transaction.getSenderAccountNumber(), transaction.getAmount());

            transaction.setOtpCode(null);
            transaction.setStatus(TransactionStatus.FLAGGED);
            transaction.setFailureReason(reason);
            Transaction saved = transactionRepository.save(transaction);

            fraudDetectionService.updateAlertStatus(saved.getId(), "BLOCKED");
            notificationService.sendFraudAlert(saved.getSenderAccountNumber(), reason);
            notificationService.sendRefundAlert(
                    saved.getSenderAccountNumber(), saved.getAmount(), reason);

            return mapToResponse(saved, reason);
        }

        // Case 3: Correct OTP -> credit receiver and complete transaction
        accountService.creditBalance(transaction.getReceiverAccountNumber(), transaction.getAmount());

        transaction.setOtpCode(null);
        transaction.setOtpVerified(true);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(LocalDateTime.now());
        transaction.setFailureReason(null);
        Transaction saved = transactionRepository.save(transaction);

        fraudDetectionService.updateAlertStatus(saved.getId(), "VERIFIED");
        notificationService.sendTransactionCompleted(
                saved.getSenderAccountNumber(), saved.getReceiverAccountNumber(), saved.getAmount());

        return mapToResponse(saved, "OTP verified! Transfer completed successfully");
    }

    public TransactionResponse getTransaction(String transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        return mapToResponse(transaction, null);
    }

    public List<TransactionResponse> getTransactionHistory(String accountNumber) {
        return transactionRepository.findBySenderAccountNumberOrderByCreatedAtDesc(accountNumber)
                .stream()
                .map(tx -> mapToResponse(tx, null))
                .collect(Collectors.toList());
    }

    private String generateOtp() {
        int otpNumber = 100000 + SECURE_RANDOM.nextInt(900000);
        return String.valueOf(otpNumber);
    }

    private TransactionResponse mapToResponse(Transaction transaction, String message) {
        TransactionResponse response = new TransactionResponse();
        response.setId(transaction.getId());
        response.setSenderAccountNumber(transaction.getSenderAccountNumber());
        response.setReceiverAccountNumber(transaction.getReceiverAccountNumber());
        response.setAmount(transaction.getAmount());
        response.setType(transaction.getType());
        response.setStatus(transaction.getStatus());
        response.setDescription(transaction.getDescription());
        response.setFailureReason(transaction.getFailureReason());
        response.setReferenceNumber(transaction.getReferenceNumber());
        response.setOtpExpiresAt(transaction.getOtpExpiresAt());
        response.setOtpVerified(transaction.isOtpVerified());
        response.setMessage(message);
        response.setCreatedAt(transaction.getCreatedAt());
        response.setCompletedAt(transaction.getCompletedAt());
        return response;
    }
}
