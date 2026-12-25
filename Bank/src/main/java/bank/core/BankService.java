package bank.core;

import bank.core.BankSnapshot.AccountState;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/** Выполняет переводы и хранит историю операций. */
public final class BankService {
  private final Map<Long, Account> accounts;
  private final List<Long> accountIds;
  // В эту очередь несколько потоков могут одновременно добавлять операции.
  private final ConcurrentLinkedQueue<Transaction> history = new ConcurrentLinkedQueue<>();
  // AtomicLong выдаёт уникальный номер, даже если потоки обращаются одновременно.
  private final AtomicLong nextId = new AtomicLong();
  private final ReentrantReadWriteLock snapshotLock = new ReentrantReadWriteLock();

  /** Копирует счета и проверяет уникальность их номеров. */
  public BankService(Collection<Account> source) {
    Map<Long, Account> loaded = new HashMap<>();
    for (Account account : source) {
      Account copy = new Account(account.getId(), account.getOwner(), account.getBalance());
      if (loaded.putIfAbsent(copy.getId(), copy) != null) {
        throw new IllegalArgumentException("Повторяющийся ID: " + copy.getId());
      }
    }
    accounts = Map.copyOf(loaded);
    accountIds = accounts.keySet().stream().sorted().toList();
  }

  public List<Long> getAccountIds() {
    return accountIds;
  }

  /** Проверяет остаток и переводит деньги между двумя счетами. */
  public Transaction transfer(long fromId, long toId, BigDecimal value) {
    if (value == null) {
      throw new IllegalArgumentException("Сумма не указана.");
    }
    BigDecimal amount = Account.normalize(value);
    if (amount.signum() <= 0) {
      throw new IllegalArgumentException("Сумма перевода должна быть положительной.");
    }

    // Переводы могут идти параллельно, а создание отчёта подождёт их завершения.
    snapshotLock.readLock().lock();
    try {
      Account from = accounts.get(fromId);
      Account to = accounts.get(toId);
      if (from == null || to == null) {
        return record(fromId, toId, amount, TransferStatus.ACCOUNT_NOT_FOUND);
      }
      if (from == to) {
        return record(fromId, toId, amount, TransferStatus.SAME_ACCOUNT);
      }

      // И для 1 → 2, и для 2 → 1 первым блокируем счёт 1, чтобы избежать deadlock.
      Account first = fromId < toId ? from : to;
      Account second = fromId < toId ? to : from;

      synchronized (first) {
        synchronized (second) {
          // Пока оба счёта заблокированы, другой поток не сможет потратить те же деньги.
          if (from.getBalance().compareTo(amount) < 0) {
            return record(fromId, toId, amount, TransferStatus.INSUFFICIENT_FUNDS);
          }
          from.debit(amount);
          to.credit(amount);
          return record(fromId, toId, amount, TransferStatus.SUCCESS);
        }
      }
    } finally {
      // Блок finally снимает блокировку даже при досрочном return.
      snapshotLock.readLock().unlock();
    }
  }

  private Transaction record(long fromId, long toId, BigDecimal amount, TransferStatus status) {
    Transaction transaction =
        new Transaction(nextId.incrementAndGet(), Instant.now(), fromId, toId, amount, status);
    history.add(transaction);
    return transaction;
  }

  /** Сохраняет балансы и историю на один и тот же момент. */
  public BankSnapshot snapshot() {
    // Останавливаем новые переводы на время копирования данных для отчёта.
    snapshotLock.writeLock().lock();
    try {
      List<AccountState> states =
          accountIds.stream()
              .map(accounts::get)
              .map(a -> new AccountState(a.getId(), a.getOwner(), a.getBalance()))
              .toList();
      // reduce складывает все остатки, начиная с нуля.
      BigDecimal total =
          states.stream()
              .map(AccountState::balance)
              .reduce(new BigDecimal("0.00"), BigDecimal::add);
      // Потоки могут добавить записи в очередь в другом порядке. Сортируем по номеру.
      List<Transaction> transactions =
          history.stream().sorted(Comparator.comparingLong(Transaction::id)).toList();
      return new BankSnapshot(states, transactions, total);
    } finally {
      snapshotLock.writeLock().unlock();
    }
  }
}
