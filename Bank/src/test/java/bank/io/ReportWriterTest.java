package bank.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import bank.core.Account;
import bank.core.BankService;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportWriterTest {
  @TempDir Path temp;

  @Test
  void writesCurrentBalancesAndBothStatuses() throws IOException {
    BankService bank =
        new BankService(
            List.of(new Account(1, "A", BigDecimal.TEN), new Account(2, "B", BigDecimal.ZERO)));
    bank.transfer(1, 2, new BigDecimal("2.50"));
    bank.transfer(1, 2, BigDecimal.TEN);
    ReportWriter.write(temp, bank.snapshot());
    assertEquals(
        List.of("id;owner;balance", "1;A;7.50", "2;B;2.50"),
        Files.readAllLines(temp.resolve("balances.csv")));
    List<String> history = Files.readAllLines(temp.resolve("transactions.csv"));
    assertEquals(3, history.size());
    assertTrue(history.get(1).endsWith(";SUCCESS"));
    assertTrue(history.get(2).endsWith(";INSUFFICIENT_FUNDS"));
    assertTrue(Files.readString(temp.resolve("report.txt")).contains("Общий баланс: 10.00"));
  }
}
