# Banking App (Single-Service Spring Boot Project)

A simplified, college-level single-service version of **FraudShield** built with **Spring Boot REST APIs + Spring Data JPA + MySQL**.

All microservices complexity has been removed:
- No Redis (OTP & fraud checks use MySQL via JPA)
- No Kafka / Zookeeper (services call each other directly in Java)
- No OpenFeign / API Gateway / Docker required
- No Razorpay keys required (payment flow is simulated cleanly for Postman testing)

## Folder Structure

```text
banking-app/
└── src/main/java/com/banking/
    ├── BankingAppApplication.java
    ├── common/         # Global exception handling for clean JSON errors
    ├── account/        # Create, view, balance, credit, deduct, block/unblock
    ├── transaction/    # Transfers + OTP verification + refund logic
    ├── payment/        # Create, complete, fail payment orders
    ├── fraud/          # 3 JPA-based fraud rules + fraud_alerts table
    └── notification/   # Console logs + notifications table
```

## How to Run

1. Make sure **MySQL** is running on `localhost:3306`.
2. Update your MySQL username/password in [application.yml](src/main/resources/application.yml) if needed (default: `root` / `root123`).
   The database `banking_db` is created automatically.
3. Run the app:
   ```bash
   mvn spring-boot:run
   ```
4. App runs on `http://localhost:8080`.

## Fraud Detection Rules (JPA + MySQL)

Every transfer runs 3 checks before completing:
1. **Velocity Check:** More than `5` transfers within 60 seconds.
2. **Unusual Amount Check:** Amount exceeds `3x` the sender's average `COMPLETED` transfer.
3. **High Balance Check:** Amount exceeds `90%` of the sender's current balance.

If any rule triggers:
- Money is deducted and held (`status: PENDING_VERIFICATION`).
- A **6-digit OTP** is generated and saved in MySQL (`otpExpiresAt` = +2 minutes).
- The OTP is printed in the console **and** saved in the `notifications` table.

When you call verify OTP:
- **Correct OTP:** Receiver gets the money, status becomes `COMPLETED`.
- **Wrong OTP:** Sender account is `BLOCKED`, money is refunded, status becomes `FLAGGED`.
- **Expired OTP:** Money is refunded, status becomes `FLAGGED`.

---

## Step-by-Step Postman Testing

### 1. Create Two Accounts
`POST http://localhost:8080/api/v1/accounts`
```json
{
  "accountHolderName": "Asha",
  "email": "asha@example.com",
  "phone": "9876543210",
  "accountType": "SAVINGS",
  "initialDeposit": 10000
}
```
Create a second account with a different email (e.g., `rahul@example.com`). Copy both `accountNumber` values.

Other account endpoints:
- `GET http://localhost:8080/api/v1/accounts`
- `GET http://localhost:8080/api/v1/accounts/{accountNumber}`
- `GET http://localhost:8080/api/v1/accounts/{accountNumber}/balance`
- `PUT http://localhost:8080/api/v1/accounts/{accountNumber}/block`
- `PUT http://localhost:8080/api/v1/accounts/{accountNumber}/unblock`
- `PUT http://localhost:8080/api/v1/accounts/{accountNumber}/credit?amount=500`
- `PUT http://localhost:8080/api/v1/accounts/{accountNumber}/deduct?amount=500`

### 2. Normal Transfer (Clean -> COMPLETED)
`POST http://localhost:8080/api/v1/transactions/transfer`
```json
{
  "senderAccountNumber": "SENDER_ACC",
  "receiverAccountNumber": "RECEIVER_ACC",
  "amount": 500,
  "description": "Lunch split"
}
```
Response status will be `COMPLETED`.

### 3. Suspicious Transfer (Triggers OTP)
Send an amount > 3x your average (e.g., `5000` after a `500` transfer), or > 90% of your balance:
`POST http://localhost:8080/api/v1/transactions/transfer`
```json
{
  "senderAccountNumber": "SENDER_ACC",
  "receiverAccountNumber": "RECEIVER_ACC",
  "amount": 5000,
  "description": "Big transfer"
}
```
Response status will be `PENDING_VERIFICATION`. Copy the transaction `id`.

### 4. View OTP (Console or Postman)
`GET http://localhost:8080/api/v1/notifications/account/{senderAccountNumber}`

Copy the 6-digit OTP from the latest notification message (or from the IDE console log).

### 5. Verify OTP
`POST http://localhost:8080/api/v1/transactions/{transactionId}/verify?otp=123456`
- Correct OTP → `COMPLETED` and money credited to receiver.
- Wrong OTP → `FLAGGED`, money refunded, sender account `BLOCKED` (use `PUT /api/v1/accounts/{accountNumber}/unblock` to unblock for more tests).

### 6. View Transaction History & Fraud Alerts
- `GET http://localhost:8080/api/v1/transactions/{transactionId}`
- `GET http://localhost:8080/api/v1/transactions/account/{accountNumber}`
- `GET http://localhost:8080/api/v1/fraud/alerts`
- `GET http://localhost:8080/api/v1/fraud/alerts/{accountNumber}`

### 7. Test Payments
1. Create order:
   `POST http://localhost:8080/api/v1/payments`
   ```json
   {
     "accountNumber": "SENDER_ACC",
     "amount": 2000,
     "description": "Add money"
   }
   ```
2. Complete payment (credits the account):
   `POST http://localhost:8080/api/v1/payments/{paymentId}/complete`
3. Or fail payment:
   `POST http://localhost:8080/api/v1/payments/{paymentId}/fail?reason=Bank+declined`
4. View payments:
   - `GET http://localhost:8080/api/v1/payments/{paymentId}`
   - `GET http://localhost:8080/api/v1/payments/account/{accountNumber}`
