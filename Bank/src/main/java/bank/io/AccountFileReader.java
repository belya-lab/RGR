package bank.io;

import bank.core.Account;
import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

/** Загружает счета из CSV-файла в кодировке UTF-8. */
public final class AccountFileReader {
  private static final Logger LOGGER = Logger.getLogger(AccountFileReader.class.getName());

  private AccountFileReader() {}

  /** Читает данные с заголовком или без него. */
  public static List<Account> read(Path file) throws IOException {
    LOGGER.info("Чтение счетов из " + file);
    List<Account> accounts = new ArrayList<>();
    Set<Long> usedIds = new HashSet<>();
    int skipped = 0;
    boolean firstDataLine = true;
    try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      String line;
      int number = 0;
      while ((line = reader.readLine()) != null) {
        number++;
        if (number == 1 && line.startsWith("\uFEFF")) {
          line = line.substring(1);
        }
        if (line.isBlank()) {
          continue;
        }
        if (firstDataLine) {
          firstDataLine = false;
          if (line.strip().equalsIgnoreCase("id;owner;balance")) {
            continue;
          }
        }
        try {
          Account account = parse(line);
          // Если номер уже встречался, add вернёт false. Сохраняем первый счёт.
          if (!usedIds.add(account.getId())) {
            throw new IllegalArgumentException("Повторяющийся ID счета.");
          }
          accounts.add(account);
        } catch (IllegalArgumentException exception) {
          // Пропускаем только ошибочную строку и продолжаем читать файл.
          skipped++;
          LOGGER.warning("Строка " + number + " пропущена: " + exception.getMessage());
        }
      }
    }
    LOGGER.info("Загружено счетов: " + accounts.size() + ", пропущено строк: " + skipped);
    return accounts;
  }

  /** Проверяет и разбирает одну строку файла. */
  public static Account parse(String line) {
    // Аргумент -1 сохраняет пустое последнее поле, чтобы заметить пропущенный баланс.
    String[] fields = line.split(";", -1);
    if (fields.length != 3) {
      throw new IllegalArgumentException("Ожидалось три поля: id;owner;balance.");
    }
    return new Account(
        Long.parseLong(fields[0].strip()),
        fields[1],
        new BigDecimal(fields[2].strip()));
  }
}
