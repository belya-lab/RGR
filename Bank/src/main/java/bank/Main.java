package bank;

import bank.core.BankService;
import bank.core.BankSnapshot;
import bank.core.BankSnapshot.AccountState;
import bank.core.Transaction;
import bank.core.TransferSimulator;
import bank.core.TransferStatus;
import bank.io.AccountFileReader;
import bank.io.ReportWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Scanner;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Консольное меню банковской симуляции. */
public final class Main {
  private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
  private static final Path OUTPUT = Path.of("output");

  private Main() {}

  /** Принимает путь к исходному CSV-файлу в первом аргументе запуска. */
  public static void main(String[] args) {
    Path input = args.length == 0 ? Path.of("data", "accounts.csv") : Path.of(args[0]);
    LOGGER.info("Запуск банковской симуляции.");
    try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
      BankService bank = new BankService(AccountFileReader.read(input));
      if (bank.getAccountIds().isEmpty()) {
        LOGGER.severe("Нет корректных банковских счетов.");
        return;
      }
      System.out.println("Загружено счетов: " + bank.getAccountIds().size());
      menu(scanner, bank);
      ReportWriter.write(OUTPUT, bank.snapshot());
    } catch (IOException | IllegalArgumentException exception) {
      LOGGER.log(Level.SEVERE, "Не удалось выполнить обработку", exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      LOGGER.log(Level.SEVERE, "Работа приложения прервана", exception);
    } finally {
      LOGGER.info("Работа приложения завершена.");
    }
  }

  private static void menu(Scanner scanner, BankService bank) throws InterruptedException {
    while (true) {
      System.out.println(
          """

          === БАНКОВСКИЕ СЧЕТА ===
          1. Просмотреть счета
          2. Выполнить перевод
          3. Запустить многопоточную симуляцию
          4. История операций (последние 20)
          5. Итоги и сохранение отчета
          0. Выход
          """);
      System.out.print("Выберите пункт: ");
      if (!scanner.hasNextLine()) {
        return;
      }
      String choice = scanner.nextLine().strip();
      try {
        switch (choice) {
          case "1" -> printAccounts(bank.snapshot());
          case "2" -> manualTransfer(scanner, bank);
          case "3" -> simulate(scanner, bank);
          case "4" -> printHistory(bank.snapshot());
          case "5" -> {
            BankSnapshot snapshot = bank.snapshot();
            printSummary(snapshot);
            ReportWriter.write(OUTPUT, snapshot);
          }
          case "0" -> {
            return;
          }
          default -> System.out.println("Неизвестный пункт меню.");
        }
      } catch (IllegalArgumentException exception) {
        LOGGER.warning("Неверный ввод: " + exception.getMessage());
        System.out.println("Ошибка: " + exception.getMessage());
      } catch (IllegalStateException | IOException exception) {
        LOGGER.log(Level.SEVERE, "Операция не выполнена", exception);
        System.out.println("Ошибка: " + exception.getMessage());
      }
    }
  }

  private static String prompt(Scanner scanner, String label) {
    System.out.print(label);
    if (!scanner.hasNextLine()) {
      throw new IllegalArgumentException("Ввод завершен.");
    }
    return scanner.nextLine().strip();
  }

  private static void manualTransfer(Scanner scanner, BankService bank) {
    long from = Long.parseLong(prompt(scanner, "ID отправителя: "));
    long to = Long.parseLong(prompt(scanner, "ID получателя: "));
    BigDecimal amount = new BigDecimal(prompt(scanner, "Сумма (например, 150.25): "));
    Transaction transaction = bank.transfer(from, to, amount);
    System.out.println(
        "Операция №" + transaction.id() + ": " + transaction.status().getDescription());
  }

  private static void simulate(Scanner scanner, BankService bank) throws InterruptedException {
    int threads = Integer.parseInt(prompt(scanner, "Количество потоков (1–64): "));
    int operations = Integer.parseInt(prompt(scanner, "Операций на поток (1–10000): "));
    TransferSimulator.Result result = new TransferSimulator(bank).run(threads, operations);
    System.out.println("Попыток перевода: " + result.attempts());
    System.out.println("Успешных: " + result.successful() + "; отклоненных: " + result.rejected());
    System.out.println("Баланс до:    " + result.before().toPlainString() + " руб.");
    System.out.println("Баланс после: " + result.after().toPlainString() + " руб.");
    System.out.println("Проверка пройдена: общая сумма и история операций сохранены.");
  }

  private static void printAccounts(BankSnapshot snapshot) {
    System.out.printf("%-7s %-30s %15s%n", "ID", "Владелец", "Баланс, руб.");
    for (AccountState account : snapshot.accounts()) {
      System.out.printf(
          "%-7d %-30s %15s%n", account.id(), account.owner(), account.balance().toPlainString());
    }
    System.out.println("Общий баланс: " + snapshot.totalBalance().toPlainString() + " руб.");
  }

  private static void printHistory(BankSnapshot snapshot) {
    if (snapshot.transactions().isEmpty()) {
      System.out.println("История пока пуста.");
      return;
    }
    // Показываем последние 20 операций. Если их меньше, начинаем с первой.
    int start = Math.max(0, snapshot.transactions().size() - 20);
    for (Transaction t : snapshot.transactions().subList(start, snapshot.transactions().size())) {
      System.out.printf(
          "#%d | %s | %d -> %d | %s руб. | %s%n",
          t.id(),
          t.timestamp(),
          t.fromId(),
          t.toId(),
          t.amount().toPlainString(),
          t.status().getDescription());
    }
    System.out.println("Полная история сохраняется в output/transactions.csv.");
  }

  private static void printSummary(BankSnapshot snapshot) {
    long success =
        snapshot.transactions().stream()
            .filter(t -> t.status() == TransferStatus.SUCCESS)
            .count();
    System.out.println("Количество счетов: " + snapshot.accounts().size());
    System.out.println("Общий баланс: " + snapshot.totalBalance().toPlainString() + " руб.");
    System.out.println("Всего операций: " + snapshot.transactions().size());
    System.out.println("Успешных: " + success);
    System.out.println("Отклоненных: " + (snapshot.transactions().size() - success));
  }
}
