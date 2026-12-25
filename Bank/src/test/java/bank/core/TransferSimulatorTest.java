package bank.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TransferSimulatorTest {
  @Test
  void randomConcurrentTransfersPreserveTotalAndHistory() throws InterruptedException {
    List<Account> accounts =
        IntStream.rangeClosed(1, 100)
            .mapToObj(i -> new Account(i, "Client " + i, new BigDecimal("1000.00")))
            .toList();
    BankService bank = new BankService(accounts);
    TransferSimulator.Result result = new TransferSimulator(bank).run(8, 1000);

    BankSnapshot state = bank.snapshot();
    assertEquals(8000, result.attempts());
    assertEquals(8000, result.successful() + result.rejected());
    assertEquals(result.before(), result.after());
    assertEquals(new BigDecimal("100000.00"), state.totalBalance());
    assertEquals(8000, state.transactions().size());
    assertEquals(8000L, state.transactions().stream().map(Transaction::id).distinct().count());
    assertTrue(state.accounts().stream().allMatch(a -> a.balance().signum() >= 0));
    assertEquals(
        (long) result.successful(),
        state.transactions().stream().filter(t -> t.status() == TransferStatus.SUCCESS).count());
  }

  @Test
  void invalidConfigurationIsRejected() {
    BankService bank = new BankService(List.of(new Account(1, "A", BigDecimal.TEN)));
    TransferSimulator simulator = new TransferSimulator(bank);
    assertThrows(IllegalArgumentException.class, () -> simulator.run(0, 5));
    assertThrows(IllegalArgumentException.class, () -> simulator.run(2, 0));
    assertThrows(IllegalArgumentException.class, () -> simulator.run(2, 5));
  }
}
