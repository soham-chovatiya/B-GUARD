package com.banking.fraud.service;

import com.banking.fraud.entity.FraudAlert;
import com.banking.fraud.model.FraudCheckResult;
import com.banking.fraud.repository.FraudAlertRepository;
import com.banking.transaction.entity.Transaction;
import com.banking.transaction.entity.TransactionStatus;
import com.banking.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Simple JPA-based fraud detection
 * Uses 3 rules:
 * 1. Velocity check: too many transactions in the last 60 seconds.
 * 2. Unusual amount check: amount exceeds 3x the sender's average completed transaction.
 * 3. Balance percentage check: amount exceeds 90% of the sender's current balance.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FraudDetectionService {

    private final TransactionRepository transactionRepository;
    private final FraudAlertRepository fraudAlertRepository;

    @Value("${fraud.max-transactions-per-minute:5}")
    private int maxTransactionsPerMinute;

    @Value("${fraud.suspicious-amount-multiplier:3.0}")
    private double suspiciousAmountMultiplier;

    @Value("${fraud.max-balance-percentage:0.90}")
    private double maxBalancePercentage;

    public FraudCheckResult checkTransaction(String accountNumber, BigDecimal amount, BigDecimal senderBalance) {
        log.info("Running fraud check - account: {}, amount: {}, balance: {}",
                accountNumber, amount, senderBalance);

        // Rule 1: Velocity check (count transactions in last 60 seconds from MySQL)
        if (isVelocityExceeded(accountNumber)) {
            return new FraudCheckResult(true,
                    "Too many transactions in 60 seconds (velocity limit exceeded)");
        }

        // Rule 2: Unusual amount check (compare with average of past COMPLETED transactions)
        if (isAmountSuspicious(accountNumber, amount)) {
            return new FraudCheckResult(true,
                    "Unusual transaction amount (exceeds " + suspiciousAmountMultiplier + "x your average)");
        }

        // Rule 3: High balance percentage check
        if (senderBalance.compareTo(BigDecimal.ZERO) > 0 && isBalanceCheckFailed(senderBalance, amount)) {
            return new FraudCheckResult(true,
                    "Transaction exceeds " + (int) (maxBalancePercentage * 100) + "% of account balance");
        }

        log.info("Fraud check passed (CLEAN) for account: {}", accountNumber);
        return new FraudCheckResult(false, null);
    }

    public void saveFraudAlert(String transactionId, String accountNumber, BigDecimal amount, String reason) {
        FraudAlert alert = new FraudAlert();
        alert.setTransactionId(transactionId);
        alert.setAccountNumber(accountNumber);
        alert.setAmount(amount);
        alert.setReason(reason);
        alert.setStatus("PENDING_OTP");
        fraudAlertRepository.save(alert);
    }

    public void updateAlertStatus(String transactionId, String status) {
        fraudAlertRepository.findByTransactionId(transactionId).ifPresent(alert -> {
            alert.setStatus(status);
            fraudAlertRepository.save(alert);
        });
    }

    public List<FraudAlert> getAlertsByAccount(String accountNumber) {
        return fraudAlertRepository.findByAccountNumberOrderByCreatedAtDesc(accountNumber);
    }

    public List<FraudAlert> getAllAlerts() {
        return fraudAlertRepository.findAll();
    }

    private boolean isVelocityExceeded(String accountNumber) {
        LocalDateTime oneMinuteAgo = LocalDateTime.now().minusSeconds(60);
        long recentCount = transactionRepository
                .countBySenderAccountNumberAndCreatedAtAfter(accountNumber, oneMinuteAgo);

        log.info("Velocity check - account: {}, recentCount: {}/{}",
                accountNumber, recentCount, maxTransactionsPerMinute);
        return recentCount >= maxTransactionsPerMinute;
    }

    private boolean isAmountSuspicious(String accountNumber, BigDecimal amount) {
        List<Transaction> completedTransactions = transactionRepository
                .findBySenderAccountNumberAndStatusOrderByCreatedAtDesc(accountNumber, TransactionStatus.COMPLETED);

        if (completedTransactions.isEmpty()) {
            return false;
        }

        BigDecimal total = BigDecimal.ZERO;
        for (Transaction tx : completedTransactions) {
            total = total.add(tx.getAmount());
        }

        BigDecimal average = total.divide(
                BigDecimal.valueOf(completedTransactions.size()), 2, RoundingMode.HALF_UP);
        BigDecimal threshold = average.multiply(BigDecimal.valueOf(suspiciousAmountMultiplier));

        log.info("Amount check - amount: {}, avg: {}, threshold: {}", amount, average, threshold);
        return amount.compareTo(threshold) > 0;
    }

    private boolean isBalanceCheckFailed(BigDecimal senderBalance, BigDecimal amount) {
        BigDecimal maxAllowed = senderBalance.multiply(BigDecimal.valueOf(maxBalancePercentage));
        log.info("Balance check - amount: {}, maxAllowed: {}", amount, maxAllowed);
        return amount.compareTo(maxAllowed) > 0;
    }
}
