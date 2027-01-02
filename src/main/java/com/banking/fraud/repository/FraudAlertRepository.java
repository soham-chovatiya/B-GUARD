package com.banking.fraud.repository;

import com.banking.fraud.entity.FraudAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, String> {

    List<FraudAlert> findByAccountNumberOrderByCreatedAtDesc(String accountNumber);

    Optional<FraudAlert> findByTransactionId(String transactionId);
}
