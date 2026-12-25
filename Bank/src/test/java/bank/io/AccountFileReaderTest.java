package bank.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import bank.core.Account;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountFileReaderTest {
  @TempDir Path temp;

  @Test
  void loadsAllHundredDemoAccounts() throws IOException {
    List<Account> accounts = AccountFileReader.read(Path.of("data", "accounts.csv"));
    assertEquals(100, accounts.size());
    assertEquals(100L, accounts.stream().map(Account::getOwner).distinct().count());
    assertEquals(100L, accounts.stream().map(Account::getId).distinct().count());
    BigDecimal total =
        accounts.stream().map(Account::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
    assertEquals(new BigDecimal("675210.19"), total);
  }

  @Test
  void parsesValidRecord() {
    Account account = AccountFileReader.parse("12;Иван Иванов;1500.25");
    assertEquals(12L, account.getId());
    assertEquals("Иван Иванов", account.getOwner());
    assertEquals(new BigDecimal("1500.25"), account.getBalance());
  }

  @Test
  void skipsIncorrectRowsAndDuplicateIds() throws IOException {
    Path file = temp.resolve("accounts.csv");
    Files.writeString(
        file,
        """
        id;owner;balance
        1;Иван;100.00
        nonsense
        1;Дубликат;99
        2;Ошибочный;-1
        3;Ольга;25.00
        4;;20
        5;Михаил;0.001
        """,
        StandardCharsets.UTF_8);
    List<Account> accounts = AccountFileReader.read(file);
    assertEquals(List.of(1L, 3L), accounts.stream().map(Account::getId).toList());
  }

  @Test
  void rejectsBadRecordAndReportsMissingFile() {
    assertThrows(IllegalArgumentException.class, () -> AccountFileReader.parse("bad"));
    assertThrows(IOException.class, () -> AccountFileReader.read(temp.resolve("missing.csv")));
  }
}
