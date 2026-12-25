package bank.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BankServiceTest {
  private BankService bank;

  @BeforeEach
  void setUp() {
    bank =
        new BankService(
            List.of(
                new Account(1, "Иван", new BigDecimal("100.00")),
                new Account(2, "Ольга", new BigDecimal("50.00"))));
  }

  @Test
  void successfulTransferPreservesTotalAndRecordsHistory() {
    Transaction transaction = bank.transfer(1, 2, new BigDecimal("25.50"));
    BankSnapshot state = bank.snapshot();
    assertEquals(TransferStatus.SUCCESS, transaction.status());
    assertEquals(new BigDecimal("74.50"), state.accounts().get(0).balance());
    assertEquals(new BigDecimal("75.50"), state.accounts().get(1).balance());
    assertEquals(new BigDecimal("150.00"), state.totalBalance());
    assertEquals(List.of(transaction), state.transactions());
  }

  @Test
  void insufficientFundsLeaveBalancesUnchanged() {
    Transaction transaction = bank.transfer(1, 2, new BigDecimal("100.01"));
    assertEquals(TransferStatus.INSUFFICIENT_FUNDS, transaction.status());
    assertEquals(new BigDecimal("100.00"), bank.snapshot().accounts().get(0).balance());
    assertEquals(new BigDecimal("50.00"), bank.snapshot().accounts().get(1).balance());
    assertEquals(1, bank.snapshot().transactions().size());
  }

  @Test
  void exactBalanceMayBeTransferred() {
    assertEquals(TransferStatus.SUCCESS, bank.transfer(1, 2, new BigDecimal("100")).status());
    assertEquals(new BigDecimal("0.00"), bank.snapshot().accounts().get(0).balance());
    assertEquals(new BigDecimal("150.00"), bank.snapshot().accounts().get(1).balance());
  }

  @Test
  void unknownAndSameAccountAreRejected() {
    assertEquals(
        TransferStatus.ACCOUNT_NOT_FOUND, bank.transfer(1, 99, BigDecimal.ONE).status());
    assertEquals(TransferStatus.SAME_ACCOUNT, bank.transfer(2, 2, BigDecimal.ONE).status());
    assertEquals(new BigDecimal("150.00"), bank.snapshot().totalBalance());
    assertEquals(2, bank.snapshot().transactions().size());
  }

  @Test
  void invalidAmountsAreNotProcessed() {
    assertThrows(IllegalArgumentException.class, () -> bank.transfer(1, 2, BigDecimal.ZERO));
    assertThrows(IllegalArgumentException.class, () -> bank.transfer(1, 2, new BigDecimal("-1")));
    assertThrows(
        IllegalArgumentException.class, () -> bank.transfer(1, 2, new BigDecimal("0.001")));
    assertTrue(bank.snapshot().transactions().isEmpty());
  }

  @Test
  void duplicateIdsAreRejected() {
    List<Account> accounts =
        List.of(new Account(1, "A", BigDecimal.ZERO), new Account(1, "B", BigDecimal.ZERO));
    assertThrows(IllegalArgumentException.class, () -> new BankService(accounts));
  }

  @Test
  void oppositeTransfersFinishAndPreserveMoney() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      // Два потока переводят деньги навстречу друг другу. Проверяем, что оба завершатся.
      Callable<Void> forward =
          () -> {
            for (int i = 0; i < 2000; i++) {
              bank.transfer(1, 2, new BigDecimal("0.01"));
            }
            return null;
          };
      Callable<Void> backward =
          () -> {
            for (int i = 0; i < 2000; i++) {
              bank.transfer(2, 1, new BigDecimal("0.01"));
            }
            return null;
          };
      List<Future<Void>> results = pool.invokeAll(List.of(forward, backward), 10, TimeUnit.SECONDS);
      for (Future<Void> future : results) {
        future.get();
      }
      BankSnapshot state = bank.snapshot();
      assertEquals(new BigDecimal("100.00"), state.accounts().get(0).balance());
      assertEquals(new BigDecimal("50.00"), state.accounts().get(1).balance());
      assertEquals(4000, state.transactions().size());
      assertEquals(4000L, state.transactions().stream().map(Transaction::id).distinct().count());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void concurrentDebitsCannotOverdraw() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Callable<Transaction>> tasks =
          IntStream.range(0, 40)
              .mapToObj(i -> (Callable<Transaction>) () -> bank.transfer(1, 2, BigDecimal.TEN))
              .toList();
      List<Future<Transaction>> results = pool.invokeAll(tasks, 10, TimeUnit.SECONDS);
      // На счёте 100 рублей. Из 40 попыток списать по 10 должны пройти ровно 10.
      int success = 0;
      for (Future<Transaction> future : results) {
        if (future.get().status() == TransferStatus.SUCCESS) {
          success++;
        }
      }
      assertEquals(10, success);
      assertEquals(new BigDecimal("0.00"), bank.snapshot().accounts().get(0).balance());
      assertEquals(new BigDecimal("150.00"), bank.snapshot().accounts().get(1).balance());
      assertEquals(40, bank.snapshot().transactions().size());
    } finally {
      pool.shutdownNow();
    }
  }
}
