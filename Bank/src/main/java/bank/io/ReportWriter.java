package bank.io;

import bank.core.BankSnapshot;
import bank.core.BankSnapshot.AccountState;
import bank.core.Transaction;
import bank.core.TransferStatus;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

/** Записывает остатки, историю переводов и общую статистику в отдельные файлы. */
public final class ReportWriter {
  private static final Logger LOGGER = Logger.getLogger(ReportWriter.class.getName());

  private ReportWriter() {}

  /** Заменяет предыдущий отчёт данными текущего сеанса. */
  public static void write(Path directory, BankSnapshot snapshot) throws IOException {
    Files.createDirectories(directory);
    try (BufferedWriter writer =
        Files.newBufferedWriter(directory.resolve("balances.csv"), StandardCharsets.UTF_8)) {
      writer.write("id;owner;balance");
      writer.newLine();
      for (AccountState account : snapshot.accounts()) {
        writer.write(
            account.id() + ";" + account.owner() + ";" + account.balance().toPlainString());
        writer.newLine();
      }
    }
    try (BufferedWriter writer =
        Files.newBufferedWriter(directory.resolve("transactions.csv"), StandardCharsets.UTF_8)) {
      writer.write("id;timestamp;fromId;toId;amount;status");
      writer.newLine();
      for (Transaction transaction : snapshot.transactions()) {
        writer.write(
            transaction.id()
                + ";"
                + transaction.timestamp()
                + ";"
                + transaction.fromId()
                + ";"
                + transaction.toId()
                + ";"
                + transaction.amount().toPlainString()
                + ";"
                + transaction.status());
        writer.newLine();
      }
    }
    long successful =
        snapshot.transactions().stream()
            .filter(t -> t.status() == TransferStatus.SUCCESS)
            .count();
    String report =
        "Итоги работы банка\n"
            + "Количество счетов: " + snapshot.accounts().size() + "\n"
            + "Общий баланс: " + snapshot.totalBalance().toPlainString() + " руб.\n"
            + "Всего операций: " + snapshot.transactions().size() + "\n"
            + "Успешные переводы: " + successful + "\n"
            + "Отклоненные переводы: " + (snapshot.transactions().size() - successful) + "\n";
    Files.writeString(directory.resolve("report.txt"), report, StandardCharsets.UTF_8);
    LOGGER.info("Результаты записаны в " + directory.toAbsolutePath());
  }
}
