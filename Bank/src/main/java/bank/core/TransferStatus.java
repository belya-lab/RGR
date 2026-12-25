package bank.core;

/** Возможные результаты попытки перевода. */
public enum TransferStatus {
  SUCCESS("Выполнен"),
  INSUFFICIENT_FUNDS("Недостаточно средств"),
  ACCOUNT_NOT_FOUND("Счет не найден"),
  SAME_ACCOUNT("Нельзя переводить на тот же счет");

  private final String description;

  TransferStatus(String description) {
    this.description = description;
  }

  public String getDescription() {
    return description;
  }
}
