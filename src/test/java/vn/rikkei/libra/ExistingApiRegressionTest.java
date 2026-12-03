package vn.rikkei.libra;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.BookRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExistingApiRegressionTest {
    @Autowired MockMvc mvc;
    @Autowired BookRepository books;

    @Test
    void matchesTitleAndAuthorIgnoringCase() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "holmes"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(2));
        mvc.perform(get("/api/books").param("keyword", "HaWkInG"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void borrowingSetsFourteenDayDeadline() throws Exception {
        mvc.perform(post("/api/loans").contentType("application/json")
                        .content("{\"bookId\":1,\"readerEmail\":\"test@example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dueDate").value(LocalDate.now().plusDays(14).toString()));
    }

    @Test
    void returningIncreasesStockOnce() throws Exception {
        int before = books.findById(1L).orElseThrow().getAvailableCopies();
        mvc.perform(post("/api/loans/1/return")).andExpect(status().isOk());
        mvc.perform(post("/api/loans/1/return"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
        mvc.perform(get("/api/books/1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableCopies").value(before + 1));
    }
}
