package com.bhavesh.fxtransfer;

import com.bhavesh.fxtransfer.dto.TransferRequest;
import com.bhavesh.fxtransfer.entity.Transaction;
import com.bhavesh.fxtransfer.repository.AccountRepository;
import com.bhavesh.fxtransfer.repository.TransactionRepository;
import com.bhavesh.fxtransfer.service.FxRateService;
import com.bhavesh.fxtransfer.service.TransferService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransferRetryTest {
    private final TransactionRepository history = mock(TransactionRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final FxRateService rates = mock(FxRateService.class);
    private final TransferService service = new TransferService(accounts, history, rates);

    private TransferRequest request() {
        var request = new TransferRequest();
        request.setFromAccountId(1L);
        request.setToAccountId(2L);
        request.setAmount(12.5);
        request.setIdempotencyKey("order-4");
        return request;
    }

    @Test
    void malformedInputNeverTouchesAnAccount() {
        for (Double amount : new Double[]{null, Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0}) {
            var request = request();
            request.setAmount(amount);
            assertThrows(IllegalArgumentException.class, () -> service.transfer(request));
        }
        verifyNoInteractions(history, accounts, rates);
    }

    @Test
    void onlyTheOriginalTransferCanReuseAKey() {
        var saved = new Transaction();
        saved.setId(8L);
        saved.setAmount(12.5);
        saved.setFromAccountId(1L);
        saved.setToAccountId(2L);
        when(history.findByIdempotencyKey("order-4")).thenReturn(Optional.of(saved));

        var request = request();
        assertEquals(8L, service.transfer(request).getId().longValue());
        request.setToAccountId(3L);
        assertThrows(IllegalArgumentException.class, () -> service.transfer(request));
        request.setToAccountId(2L);
        request.setAmount(17.0);
        assertThrows(IllegalArgumentException.class, () -> service.transfer(request));
        verifyNoInteractions(accounts, rates);
    }
}
