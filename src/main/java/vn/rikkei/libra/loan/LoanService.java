package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BusinessException;
import vn.rikkei.libra.common.ResourceNotFoundException;

@Service
@Transactional
public class LoanService {

    /** Mỗi lượt mượn được giữ sách 14 ngày. */
    public static final int LOAN_DAYS = 14;

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;

    public LoanService(LoanRepository loanRepository, BookRepository bookRepository) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
    }

    public LoanResponse borrow(CreateLoanRequest req) {
        Book book = findBookForUpdate(req.bookId());
        if (book.getAvailableCopies() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_COPY_AVAILABLE", "Sách đã được mượn hết");
        }
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail(req.readerEmail().trim().toLowerCase(Locale.ROOT));
        LocalDate today = LocalDate.now();
        loan.setBorrowedAt(today);
        loan.setDueDate(today.plusDays(LOAN_DAYS));
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse returnBook(Long loanId) {
        Loan loan = findLoanForUpdate(loanId);
        requireUnreturned(loan);
        loan.setReturnedAt(LocalDate.now());
        Book book = findBookForUpdate(loan.getBook().getId());
        book.setAvailableCopies(book.getAvailableCopies() + 1);
        return LoanResponse.from(loan);
    }

    public LoanResponse renew(Long loanId) {
        Loan loan = findLoanForUpdate(loanId);
        requireUnreturned(loan);
        if (loan.getDueDate().isBefore(LocalDate.now())) {
            throw new BusinessException(HttpStatus.CONFLICT, "OVERDUE", "Lượt mượn đã quá hạn");
        }
        if (loan.getRenewCount() >= 2) {
            throw new BusinessException(HttpStatus.CONFLICT, "RENEW_LIMIT", "Lượt mượn đã gia hạn hai lần");
        }
        loan.setDueDate(loan.getDueDate().plusDays(7));
        loan.setRenewCount(loan.getRenewCount() + 1);
        return LoanResponse.from(loan);
    }

    @Transactional(readOnly = true)
    public List<ReaderLoanResponse> readerLoans(String email, ReaderLoanResponse.Status status) {
        LocalDate today = LocalDate.now();
        return loanRepository.findByReaderEmailIgnoreCaseOrderByDueDateAscIdAsc(email).stream()
                .map(loan -> ReaderLoanResponse.from(loan, today))
                .filter(loan -> status == null || loan.status() == status)
                .toList();
    }

    private Loan findLoanForUpdate(Long id) {
        return loanRepository.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + id));
    }

    private Book findBookForUpdate(Long id) {
        return bookRepository.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sách id=" + id));
    }

    private void requireUnreturned(Loan loan) {
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
    }
}
