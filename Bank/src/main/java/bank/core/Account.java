package bank.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Банковский счёт с неизменяемым номером и владельцем. */
public final class Account {
  private final long id;
  private final String owner;
  // BigDecimal хранит десятичные суммы без погрешностей типа double.
  private BigDecimal balance;

  /** Создаёт счёт и проверяет начальный баланс. */
  public Account(long id, String owner, BigDecimal balance) {
    if (id <= 0) {
      throw new IllegalArgumentException("ID счета должен быть положительным.");
    }
    if (owner == null || owner.isBlank()) {
      throw new IllegalArgumentException("Не указано имя владельца.");
    }
    this.id = id;
    this.owner = owner.strip();
    this.balance = normalize(balance);
    if (this.balance.signum() < 0) {
      throw new IllegalArgumentException("Начальный баланс не может быть отрицательным.");
    }
  }

  public long getId() {
    return id;
  }

  public String getOwner() {
    return owner;
  }

  public synchronized BigDecimal getBalance() {
    return balance;
  }

  synchronized void debit(BigDecimal amount) {
    balance = balance.subtract(amount);
  }

  synchronized void credit(BigDecimal amount) {
    balance = balance.add(amount);
  }

  static BigDecimal normalize(BigDecimal value) {
    if (value == null) {
      throw new IllegalArgumentException("Сумма не указана.");
    }
    try {
      // UNNECESSARY запрещает округление. Например, сумму 1,005 руб. отклоняем.
      return value.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException(
          "Допустимо не более двух знаков после запятой.", exception);
    }
  }
}
