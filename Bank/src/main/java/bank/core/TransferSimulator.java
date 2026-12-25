package bank.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Запускает случайные переводы между счетами одного банка. */
public final class TransferSimulator {
  private static final Logger LOGGER = Logger.getLogger(TransferSimulator.class.getName());
  private final BankService bank;

  /** Связывает симулятор с банком. */
  public TransferSimulator(BankService bank) {
    this.bank = bank;
  }

  /** Итоги одного запуска без предыдущих операций. */
  public record Result(
      int threads,
      int attempts,
      int successful,
      int rejected,
      BigDecimal before,
      BigDecimal after) {}

  /** Запускает пул потоков и проверяет результаты всех переводов. */
  public Result run(int threads, int operationsPerThread) throws InterruptedException {
    if (threads < 1 || threads > 64 || operationsPerThread < 1 || operationsPerThread > 10000) {
      throw new IllegalArgumentException("Потоки: 1–64; операций на поток: 1–10000.");
    }
    List<Long> ids = bank.getAccountIds();
    if (ids.size() < 2) {
      throw new IllegalArgumentException("Для симуляции нужны минимум два счета.");
    }

    BankSnapshot before = bank.snapshot();
    LOGGER.info(
        "Начало симуляции: потоков=" + threads + ", операций на поток=" + operationsPerThread);
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    List<Callable<Integer>> tasks = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      // Лямбда задаёт работу для пула. Каждая задача вернёт число успешных переводов.
      tasks.add(() -> work(ids, operationsPerThread));
    }

    int successful = 0;
    try {
      // invokeAll ждёт завершения всех задач. Результат каждой получаем через get().
      List<Future<Integer>> futures = pool.invokeAll(tasks);
      for (Future<Integer> future : futures) {
        successful += future.get();
      }
    } catch (ExecutionException exception) {
      LOGGER.log(Level.SEVERE, "Ошибка рабочего потока", exception.getCause());
      throw new IllegalStateException("Симуляция прервана из-за ошибки потока.", exception);
    } catch (InterruptedException exception) {
      LOGGER.log(Level.SEVERE, "Симуляция прервана", exception);
      throw exception;
    } finally {
      pool.shutdownNow();
      if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
        LOGGER.severe("Не удалось завершить пул потоков.");
      }
    }

    BankSnapshot after = bank.snapshot();
    int attempts = threads * operationsPerThread;
    // Проверяем общую сумму, число новых записей и отсутствие отрицательных остатков.
    if (before.totalBalance().compareTo(after.totalBalance()) != 0
        || after.transactions().size() - before.transactions().size() != attempts
        || after.accounts().stream().anyMatch(a -> a.balance().signum() < 0)) {
      LOGGER.severe("Нарушена целостность состояния банка.");
      throw new IllegalStateException("Ошибка: нарушен инвариант баланса или истории.");
    }
    LOGGER.info("Симуляция завершена. Переводов: " + attempts + ", успешных: " + successful);
    return new Result(
        threads,
        attempts,
        successful,
        attempts - successful,
        before.totalBalance(),
        after.totalBalance());
  }

  private int work(List<Long> ids, int operations) throws InterruptedException {
    ThreadLocalRandom random = ThreadLocalRandom.current();
    int successful = 0;
    for (int i = 0; i < operations; i++) {
      if (Thread.currentThread().isInterrupted()) {
        throw new InterruptedException("Рабочий поток прерван.");
      }
      int fromIndex = random.nextInt(ids.size());
      // Пропускаем индекс отправителя, чтобы он не стал получателем.
      int toIndex = random.nextInt(ids.size() - 1);
      if (toIndex >= fromIndex) {
        toIndex++;
      }
      // Случайную сумму от 100 до 100 000 копеек переводим в рубли с точностью до копейки.
      BigDecimal amount = BigDecimal.valueOf(random.nextLong(100, 100001), 2);
      Transaction transaction = bank.transfer(ids.get(fromIndex), ids.get(toIndex), amount);
      if (transaction.status() == TransferStatus.SUCCESS) {
        successful++;
      }
    }
    return successful;
  }
}
