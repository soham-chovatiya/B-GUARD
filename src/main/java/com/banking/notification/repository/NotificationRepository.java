package com.banking.notification.repository;

import com.banking.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {

    List<Notification> findByAccountNumberOrderByCreatedAtDesc(String accountNumber);
}
