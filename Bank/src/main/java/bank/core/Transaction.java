package bank.core;

import java.math.BigDecimal;
import java.time.Instant;

/** Неизменяемая запись об успешной или отклонённой попытке перевода. */
public record Transaction(
    long id,
    Instant timestamp,
    long fromId,
    long toId,
    BigDecimal amount,
    TransferStatus status) {}
