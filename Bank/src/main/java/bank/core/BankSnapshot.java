package bank.core;

import java.math.BigDecimal;
import java.util.List;

/** Состояние банка на момент формирования отчёта. */
public record BankSnapshot(
    List<AccountState> accounts, List<Transaction> transactions, BigDecimal totalBalance) {

  /** Копирует списки, чтобы последующие переводы не изменили готовый отчёт. */
  public BankSnapshot {
    accounts = List.copyOf(accounts);
    transactions = List.copyOf(transactions);
  }

  /** Данные одного счёта на момент создания снимка. */
  public record AccountState(long id, String owner, BigDecimal balance) {}
}
