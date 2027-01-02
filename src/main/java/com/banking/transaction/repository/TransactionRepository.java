package com.banking.transaction.repository;

import com.banking.transaction.entity.Transaction;
import com.banking.transaction.entity.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, String> {

    List<Transaction> findBySenderAccountNumberOrderByCreatedAtDesc(String accountNumber);

    List<Transaction> findBySenderAccountNumberAndStatusOrderByCreatedAtDesc(String accountNumber, TransactionStatus status);

    long countBySenderAccountNumberAndCreatedAtAfter(String accountNumber, LocalDateTime since);
}
