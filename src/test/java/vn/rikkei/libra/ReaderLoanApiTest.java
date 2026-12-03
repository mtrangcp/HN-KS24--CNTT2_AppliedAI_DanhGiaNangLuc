package vn.rikkei.libra;

import jakarta.persistence.EntityManager;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReaderLoanApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    @Test
    void dueTodayCanRenewTwiceFromExistingDeadline() throws Exception {
        LocalDate today = LocalDate.now();
        jdbc.update("update loans set due_date = ? where id = 1", today);
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "ACTIVE"))
                .andExpect(jsonPath("$[0].overdueDays").value(0))
                .andExpect(jsonPath("$[0].lateFee").value(0));
        mvc.perform(post("/api/loans/1/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value(today.plusDays(7).toString()))
                .andExpect(jsonPath("$.renewCount").value(1));
        mvc.perform(post("/api/loans/1/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value(today.plusDays(14).toString()))
                .andExpect(jsonPath("$.renewCount").value(2));
        mvc.perform(post("/api/loans/1/renew"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("RENEW_LIMIT"));
    }

    @Test
    void rejectsRenewalsInBusinessRuleOrder() throws Exception {
        jdbc.update("update loans set renew_count = 2 where id in (2, 3)");
        mvc.perform(post("/api/loans/9999/renew"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mvc.perform(post("/api/loans/3/renew"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
        mvc.perform(post("/api/loans/2/renew"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("OVERDUE"));
    }

    @Test
    void listsSortedLoansAndCalculatesFees() throws Exception {
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].status").value("OVERDUE"))
                .andExpect(jsonPath("$[0].overdueDays").value(6))
                .andExpect(jsonPath("$[0].lateFee").value(30000))
                .andExpect(jsonPath("$[1].status").value("ACTIVE"));
        mvc.perform(get("/api/readers/binh.tran@example.com/loans").param("status", "RETURNED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].overdueDays").value(4))
                .andExpect(jsonPath("$[0].lateFee").value(20000));
        jdbc.update("update loans set returned_at = dateadd(day, -1, due_date) where id = 3");
        entities.clear();
        mvc.perform(get("/api/readers/binh.tran@example.com/loans").param("status", "RETURNED"))
                .andExpect(jsonPath("$[0].lateFee").value(0));
    }

    @Test
    void breaksDateTiesByIdAndHandlesInvalidFiltersAndUnknownReaders() throws Exception {
        jdbc.update("update loans set due_date = (select due_date from loans where id = 1) where id = 2");
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "ACTIVE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[1].id").value(2));
        mvc.perform(get("/api/readers/unknown@example.com/loans"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
