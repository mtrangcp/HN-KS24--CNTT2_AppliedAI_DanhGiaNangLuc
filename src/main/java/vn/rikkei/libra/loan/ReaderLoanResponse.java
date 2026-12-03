package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public record ReaderLoanResponse(Long id, Long bookId, String bookTitle, LocalDate borrowedAt,
                                 LocalDate dueDate, LocalDate returnedAt, Integer renewCount,
                                 Status status, long overdueDays, long lateFee) {

    public enum Status { ACTIVE, OVERDUE, RETURNED }

    static ReaderLoanResponse from(Loan loan, LocalDate today) {
        LoanResponse data = LoanResponse.from(loan);
        LocalDate returnedAt = data.returnedAt();
        Status status = returnedAt != null ? Status.RETURNED
                : data.dueDate().isBefore(today) ? Status.OVERDUE : Status.ACTIVE;
        LocalDate feeDate = returnedAt == null ? today : returnedAt;
        long overdueDays = Math.max(0, ChronoUnit.DAYS.between(data.dueDate(), feeDate));
        return new ReaderLoanResponse(data.id(), data.bookId(), data.bookTitle(), data.borrowedAt(),
                data.dueDate(), returnedAt, data.renewCount(), status, overdueDays, overdueDays * 5_000);
    }
}
