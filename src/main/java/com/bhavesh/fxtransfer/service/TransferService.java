package com.bhavesh.fxtransfer.service;

import com.bhavesh.fxtransfer.dto.TransactionResponse;
import com.bhavesh.fxtransfer.dto.TransferRequest;
import com.bhavesh.fxtransfer.entity.Account;
import com.bhavesh.fxtransfer.entity.Transaction;
import com.bhavesh.fxtransfer.exception.InsufficientBalanceException;
import com.bhavesh.fxtransfer.exception.ResourceNotFoundException;
import com.bhavesh.fxtransfer.repository.AccountRepository;
import com.bhavesh.fxtransfer.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class TransferService {
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final FxRateService fxRateService;

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           FxRateService fxRateService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.fxRateService = fxRateService;
    }

    @Transactional
    public TransactionResponse transfer(TransferRequest request) {

        if (request == null || request.getFromAccountId() == null || request.getToAccountId() == null) {
            throw new IllegalArgumentException("Both accounts are required");
        }
        Double amount = request.getAmount();
        if (amount == null || !Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException("Enter a positive transfer amount");
        }
        String key = request.getIdempotencyKey();
        if (key == null || key.isBlank() || key.length() > 255) {
            throw new IllegalArgumentException("Supply a request key of up to 255 characters");
        }
        var existing = transactionRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            var previous = existing.get();
            if (!amount.equals(previous.getAmount())
                    || !request.getFromAccountId().equals(previous.getFromAccountId())
                    || !request.getToAccountId().equals(previous.getToAccountId())) {
                throw new IllegalArgumentException("This key belongs to a different transfer");
            }
            return mapToResponse(previous);
        }

        Account from = accountRepository.findById(request.getFromAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Source account not found with id: " + request.getFromAccountId()));

        Account to = accountRepository.findById(request.getToAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Target account not found with id: " + request.getToAccountId()));

        if (from.getId().equals(to.getId())) {
            throw new IllegalArgumentException(
                    "Cannot transfer to the same account");
        }

        Double rate = fxRateService.getRate(from.getCurrency(), to.getCurrency());
        Double fee = fxRateService.calculateFee(request.getAmount());
        Double totalDeducted = request.getAmount() + fee;
        Double convertedAmount = request.getAmount() * rate;

        Transaction transaction = new Transaction();
        transaction.setFromAccountId(from.getId());
        transaction.setToAccountId(to.getId());
        transaction.setAmount(request.getAmount());
        transaction.setFee(fee);
        transaction.setFromCurrency(from.getCurrency());
        transaction.setToCurrency(to.getCurrency());
        transaction.setExchangeRate(rate);
        transaction.setIdempotencyKey(request.getIdempotencyKey());
        transaction.setStatus("PENDING");
        transaction.setFailureReason(null);

        if (totalDeducted > from.getBalance()) {
            transaction.setStatus("FAILED");
            transaction.setFailureReason(
                    "Insufficient balance. Required: " + totalDeducted
                            + " " + from.getCurrency()
                            + ", Available: " + from.getBalance());
            transactionRepository.save(transaction);
            throw new InsufficientBalanceException(transaction.getFailureReason());
        }

        from.setBalance(from.getBalance() - totalDeducted);
        to.setBalance(to.getBalance() + convertedAmount);

        accountRepository.save(from);
        accountRepository.save(to);

        transaction.setStatus("COMPLETED");
        transactionRepository.save(transaction);

        return mapToResponse(transaction);
    }

    public List<TransactionResponse> getTransactionHistory(Long accountId) {
        accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found with id: " + accountId));

        return transactionRepository
                .findByFromAccountIdOrToAccountId(accountId, accountId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private TransactionResponse mapToResponse(Transaction t) {
        TransactionResponse response = new TransactionResponse();
        response.setId(t.getId());
        response.setFromAccountId(t.getFromAccountId());
        response.setToAccountId(t.getToAccountId());
        response.setAmount(t.getAmount());
        response.setFee(t.getFee());
        response.setFromCurrency(t.getFromCurrency());
        response.setToCurrency(t.getToCurrency());
        response.setExchangeRate(t.getExchangeRate());
        response.setStatus(t.getStatus());
        response.setFailureReason(t.getFailureReason());
        response.setCreatedAt(t.getCreatedAt());
        return response;
    }
}
