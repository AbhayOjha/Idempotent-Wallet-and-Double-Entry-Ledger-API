# Idempotent Wallet and Double Entry Ledger API

A wallet API built with Spring Boot. You can create accounts, deposit money, transfer between accounts and see a ledger of every debit and credit.

Java 17, Spring Boot 3.3, Spring Data JPA, H2 (PostgreSQL optional), JUnit 5, Mockito, Swagger.

## Run it

    mvn spring-boot:run
    mvn test

It uses in-memory H2, so there is nothing to install. Swagger UI is at http://localhost:8080/swagger-ui.html.

For PostgreSQL, run `docker compose up -d` and start the app with `-Dspring-boot.run.profiles=postgres`.

## Endpoints

- `POST /api/accounts` create an account, body `{"ownerName": "alice"}`
- `GET /api/accounts/{id}` get balance and details
- `POST /api/accounts/{id}/deposits` add money, body `{"amount": 100}`
- `POST /api/transfers` send money, needs an `Idempotency-Key` header
- `GET /api/accounts/{id}/ledger` debit and credit history, supports `page` and `size`

Account 1 is an internal funding account created at startup, so your first account gets id 2.

Errors: 400 bad input, 404 account not found, 409 conflict (just retry), 422 not enough money or key reused with different data.

## Idempotency

The client makes up the `Idempotency-Key` (any unique string, a UUID is fine) and sends the same one when it retries.

    curl -X POST localhost:8080/api/transfers \
      -H "Content-Type: application/json" \
      -H "Idempotency-Key: order-1001" \
      -d '{"fromAccountId": 2, "toAccountId": 3, "amount": 25.50}'

Run that twice. The first call returns 201 and moves the money. The second returns 200 with the same transfer and the balances do not change. The same key with a different amount returns 422.

How a transfer is handled:

    client -> TransferService: key already used?
      yes -> return the old result
      no  -> TransferExecutor (one transaction):
               insert transfer (unique key)
               load both accounts
               update balances
               insert debit row + credit row

If two identical requests arrive at the same time, the unique constraint on `idempotency_key` lets only one insert through. The other one catches the error, reads the first transfer and returns it.

`TransferService` is not transactional on purpose. It needs to catch the duplicate-key error after the transaction has rolled back, so the actual work is in a separate class, `TransferExecutor`.

## Other things worth knowing

- Money is `BigDecimal` with 4 decimal places. More than 4 is rejected, not rounded.
- Each transfer writes one debit and one credit in the same transaction.
- Accounts have a `@Version` column. If two transfers touch the same account at once, one fails with 409.
- A deposit is a transfer from the internal account to the user. I don't update the internal account's balance, because every deposit would then fight over that one row.
- If a transfer fails, for example not enough money, everything rolls back, including the key. A retry later can still work.

## Tests

One test starts 30 threads that each try to send 10 from an account with 100. It checks the balance never goes below zero and the total money stays the same. Another test sends the same key from 20 threads and checks only one transfer is created. There are also a few Mockito tests for the idempotency logic.

## Problems I ran into

- Swagger showed the ledger paging as one JSON box. Adding `@ParameterObject` fixed it.
- Swagger's default `sort` value is the word "string", which caused a 500. It now returns 400.
- A validation method in the transfer request showed up as a fake field in Swagger. I hid it with `@JsonIgnore` and `@Schema(hidden = true)`.

## Not done

Login, multiple currencies, database migrations (tables are created by Hibernate), key expiry and refunds.
