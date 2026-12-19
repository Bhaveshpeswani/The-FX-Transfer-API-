# FX Transfer API

A Spring Boot exercise in transferring test balances between currency accounts

## What happens on a retry?

A transfer from account 1 to account 2 for 12.50 has a request key
If the client loses the response and sends the same transfer again after it completes, the service returns the recorded result
Change the amount or either account and the service rejects the reused key

[Read the retry tests](src/test/java/com/bhavesh/fxtransfer/TransferRetryTest.java)

## Run locally

Use Java 21 and Maven

```sh
mvn verify
mvn spring-boot:run
```

Open [the dashboard](http://localhost:8080) and create two EUR accounts for a local example
The default H2 database is temporary
A cross currency transfer also needs an ExchangeRate API key in FX_API_KEY

## Limits

Use fictional balances only
The example uses floating point amounts and has no account authentication
Simultaneous requests still need database enforcement of unique keys and coordinated balance updates
