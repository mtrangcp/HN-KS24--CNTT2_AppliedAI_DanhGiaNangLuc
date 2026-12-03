package vn.rikkei.libra.loan;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.rikkei.libra.common.BadRequestException;

@RestController
public class ReaderLoanController {
    private final LoanService loanService;

    public ReaderLoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @GetMapping("/api/readers/{email}/loans")
    public List<ReaderLoanResponse> loans(@PathVariable String email,
                                          @RequestParam(required = false) String status) {
        ReaderLoanResponse.Status filter;
        try {
            filter = status == null ? null : ReaderLoanResponse.Status.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("status phải là ACTIVE, OVERDUE hoặc RETURNED");
        }
        return loanService.readerLoans(email, filter);
    }
}
