# B-GUARD

> **Your Payment Transfer Is Our Responsibility.**

A banking backend built with **Java, Spring Boot, Spring Data JPA and MySQL**. It handles accounts, fund transfers, payments, transaction tracking, rule-based fraud detection, OTP verification and automatic refunds.

## 📑 Contents

- [Features](#-features)
- [Technology Stack](#️-technology-stack)
- [Architecture](#️-architecture)
- [Fraud Detection](#-fraud-detection)
- [API Flows](#-api-flows)
- [Transaction Status](#-transaction-status)
- [Project Structure](#-project-structure)
- [Setup](#️-setup)
- [API Reference](#-api-reference)

---

## 🚀 Features

| Module | What it does |
|---|---|
| **Accounts** | Create and view accounts, check balance, credit, deduct, block and unblock |
| **Transfers** | Move money between accounts, check balance, record status |
| **Fraud Detection** | Three rules that flag suspicious transfers |
| **OTP Verification** | 6-digit OTP, stored in MySQL, valid for 2 minutes |
| **Payments** | Create, complete or fail payment orders |
| **Notifications** | Store transaction and OTP notifications (OTP is printed to the console for testing) |

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| Java 17+ | Backend programming |
| Spring Boot | Application framework |
| Spring Web | REST APIs |
| Spring Data JPA and Hibernate | Database access and ORM |
| MySQL | Relational database |
| Maven | Dependency management |
| Postman | API testing |

---

## 🏗️ Architecture

### Services

| Service | Responsibility |
|---|---|
| `AccountService` | Accounts, balances, blocking |
| `TransactionService` | Transfers and OTP verification |
| `PaymentService` | Payment orders |
| `FraudDetectionService` | Fraud rules and alerts |
| `NotificationService` | Notifications |

---

## 🔍 Fraud Detection

| Rule | A transfer is suspicious when |
|---|---|
| Velocity Check | There are more than 5 transfers within 60 seconds |
| Unusual Amount Check | The amount is more than 3× the sender's average completed transfer |
| High Balance Check | The amount is more than 90% of the sender's current balance |

A **wrong OTP** also blocks the sender's account.

---

## 🔄 API Flows

### 1. Create Account
`POST /api/v1/accounts` → **201 Created**

### 2. Clean Transfer
`POST /api/v1/transactions/transfer` → **201 Created**

Example: ₹500 out of ₹10,000 passes all three checks.

### 3. Suspicious Transfer (OTP)
`POST /api/v1/transactions/transfer` → **201 Created**

Example: ₹5,000 is more than 3× the average of ₹500 (limit ₹1,500).

### 4. Verify OTP (Correct)
`POST /api/v1/transactions/{transactionId}/verify?otp=482913` → **200 OK**

### 5. Verify OTP (Wrong)
`POST /api/v1/transactions/{transactionId}/verify?otp=000000` → **200 OK**

The request is processed, but the transaction is rejected.

### 6. Complete Payment
`POST /api/v1/payments/{paymentId}/complete` → **200 OK**

First create an order with `POST /api/v1/payments` (status `CREATED`, **201**).

### 7. Error Handling
Example: insufficient funds → **400 Bad Request**. A missing ID returns **404**.

---

## 📌 Transaction Status

| Status | Meaning |
|---|---|
| `COMPLETED` | Transfer finished successfully |
| `PENDING_VERIFICATION` | Waiting for OTP |
| `FLAGGED` | Verification failed |

## 📂 Project Structure

```text
banking-app/
└── src/main/
    ├── java/com/banking/
    │   ├── BankingAppApplication.java
    │   ├── common/         # Global exception handling
    │   ├── account/        # Account management
    │   ├── transaction/    # Transfers and OTP verification
    │   ├── payment/        # Payment processing
    │   ├── fraud/          # Fraud detection and alerts
    │   └── notification/   # Notifications
    └── resources/
        └── application.yml
```

---

## ⚙️ Setup

**Prerequisites:** JDK 17+, MySQL Server, Maven, Postman

**1. Clone the repository**

```bash
git clone YOUR_REPOSITORY_URL
```

**2. Configure MySQL** in `src/main/resources/application.yml`

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/banking_db
    username: root
    password: YOUR_PASSWORD
```

**3. Run the application**

```bash
mvn spring-boot:run
```

The app runs at `http://localhost:8080`.

---

## 🧪 API Reference

| Operation | Method | Endpoint |
|---|---|---|
| Create account | POST | `/api/v1/accounts` |
| Get all accounts | GET | `/api/v1/accounts` |
| Get account | GET | `/api/v1/accounts/{accountNumber}` |
| Check balance | GET | `/api/v1/accounts/{accountNumber}/balance` |
| Block account | PUT | `/api/v1/accounts/{accountNumber}/block` |
| Unblock account | PUT | `/api/v1/accounts/{accountNumber}/unblock` |
| Fund transfer | POST | `/api/v1/transactions/transfer` |
| Verify OTP | POST | `/api/v1/transactions/{transactionId}/verify?otp={otp}` |
| Transaction history | GET | `/api/v1/transactions/account/{accountNumber}` |
| Fraud alerts | GET | `/api/v1/fraud/alerts` |
| Create payment | POST | `/api/v1/payments` |
| Complete payment | POST | `/api/v1/payments/{paymentId}/complete` |
| Fail payment | POST | `/api/v1/payments/{paymentId}/fail` |

---

## 🎯 Project Objective

To understand and implement backend banking operations, with a focus on transaction management, database integration, REST API development and rule-based fraud detection.

**Built with Java and Spring Boot.**