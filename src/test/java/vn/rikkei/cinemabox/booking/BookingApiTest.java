package vn.rikkei.cinemabox.booking;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.movie.Movie;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Showtime createTestShowtime(long price, int availableSeats) {
        Movie movie = movieRepository.findById(1L).orElseThrow();
        Room room = roomRepository.findById(1L).orElseThrow();
        Showtime s = new Showtime();
        s.setMovie(movie);
        s.setRoom(room);
        s.setStartTime(LocalDateTime.of(2026, 12, 20, 19, 0));
        s.setPrice(price);
        s.setAvailableSeats(availableSeats);
        return showtimeRepository.saveAndFlush(s);
    }

    @Test
    void datVeThanhCong_standardVaGoldGiam20PhanTram() throws Exception {
        Showtime showtime = createTestShowtime(80_000L, 10);

        // Khách STANDARD (id=2): 2 * 80.000 = 160.000
        String bodyStandard = """
                {"customerId": 2, "showtimeId": %d, "quantity": 2}
                """.formatted(showtime.getId());
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyStandard))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(showtime.getId()))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        // Khách GOLD (id=1): 1 * 80.000 * 80% = 64.000
        String bodyGold = """
                {"customerId": 1, "showtimeId": %d, "quantity": 1}
                """.formatted(showtime.getId());
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyGold))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(64000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        Showtime updated = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(7, updated.getAvailableSeats());
    }

    @Test
    void datVeLoiDauVaoVaKhongTimThay_traDungMaLoi() throws Exception {
        // quantity = 7 (> 6) và thiếu showtimeId -> 400 VALIDATION_FAILED
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 2, \"quantity\": 7}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isNotEmpty());

        // JSON hỏng -> 400 BAD_REQUEST
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // Khách không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 99999, \"showtimeId\": 1, \"quantity\": 1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Suất chiếu không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 2, \"showtimeId\": 99999, \"quantity\": 1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void datVeKhongDuGhe_tra409VaKhongDoiDuLieu() throws Exception {
        Showtime showtime = createTestShowtime(100_000L, 2);

        String body = """
                {"customerId": 2, "showtimeId": %d, "quantity": 3}
                """.formatted(showtime.getId());
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(2, after.getAvailableSeats());
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE showtime_id = ?", Integer.class, showtime.getId());
        assertEquals(0, count);
    }

    @Test
    void thanhToanBiTuChoi_tra402VaHoanTacDuLieu() throws Exception {
        // Giá 250.000 x 5 = 1.250.000 (> 1.000.000) -> FakePaymentGateway từ chối
        Showtime showtime = createTestShowtime(250_000L, 10);

        String body = """
                {"customerId": 2, "showtimeId": %d, "quantity": 5}
                """.formatted(showtime.getId());
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(10, after.getAvailableSeats(), "Số ghế phải được hoàn tác nguyên vẹn");
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE showtime_id = ?", Integer.class, showtime.getId());
        assertEquals(0, count, "Không được lưu vé CONFIRMED khi thanh toán thất bại");
    }

    @Test
    void huyVeThanhCongVaChanHuyLanHai() throws Exception {
        Showtime showtime = createTestShowtime(100_000L, 10);
        String body = """
                {"customerId": 2, "showtimeId": %d, "quantity": 3}
                """.formatted(showtime.getId());

        MvcResult createRes = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(createRes.getResponse().getContentAsString());
        long bookingId = json.get("id").asLong();
        assertEquals(7, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

        // Huỷ lần 1 -> 200 CANCELLED và hoàn lại 3 ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

        // Huỷ lần 2 -> 409 INVALID_STATE
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

        // Huỷ vé không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings/999999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void rangBuocCoSoDuLieu_chanSoGheAm() {
        Showtime showtime = createTestShowtime(100_000L, 5);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = ?", showtime.getId()));
    }

    @Test
    void datVeDongThoiCungMotSuat_khongBanVuotVaKhongTuChoiNham() throws Exception {
        int initialSeats = 8;
        int totalThreads = 20;
        Showtime showtime = createTestShowtime(100_000L, initialSeats);

        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        String body = """
                {"customerId": 2, "showtimeId": %d, "quantity": 1}
                """.formatted(showtime.getId());

        for (int i = 0; i < totalThreads; i++) {
            tasks.add(() -> {
                startGate.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        startGate.countDown();

        int successCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int status = f.get();
            if (status == 201) {
                successCount++;
            } else if (status == 409) {
                conflictCount++;
            } else {
                fail("Mã HTTP không mong đợi: " + status);
            }
        }
        pool.shutdown();

        assertEquals(initialSeats, successCount, "Phải bán đúng bằng số ghế còn lại");
        assertEquals(totalThreads - initialSeats, conflictCount);

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(0, after.getAvailableSeats());

        Integer confirmedTickets = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' AND payment_ref IS NOT NULL",
                Integer.class, showtime.getId());
        assertEquals(initialSeats, confirmedTickets);
    }

    @Test
    void datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeDung() throws Exception {
        int initialSeats = 20;
        Showtime showtime = createTestShowtime(250_000L, initialSeats);

        int validRequests = 6;   // mỗi request 2 vé = 500.000đ -> 201 (tổng 12 vé, luôn còn >= 8 ghế)
        int failedRequests = 6;  // mỗi request 5 vé = 1.250.000đ -> luôn đủ ghế nhưng vượt hạn mức -> 402 PAYMENT_FAILED
        int totalThreads = validRequests + failedRequests;

        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Integer>> validFutures = new ArrayList<>();
        List<Future<Integer>> failedFutures = new ArrayList<>();

        String validBody = """
                {"customerId": 2, "showtimeId": %d, "quantity": 2}
                """.formatted(showtime.getId());
        String failedBody = """
                {"customerId": 2, "showtimeId": %d, "quantity": 5}
                """.formatted(showtime.getId());

        for (int i = 0; i < validRequests; i++) {
            validFutures.add(pool.submit(() -> {
                startGate.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                        .andReturn().getResponse().getStatus();
            }));
        }
        for (int i = 0; i < failedRequests; i++) {
            failedFutures.add(pool.submit(() -> {
                startGate.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(failedBody))
                        .andReturn().getResponse().getStatus();
            }));
        }

        startGate.countDown();

        for (Future<Integer> f : validFutures) {
            assertEquals(201, f.get(), "Request hợp lệ phải thành công khi suất chiếu còn đủ ghế");
        }
        for (Future<Integer> f : failedFutures) {
            assertEquals(402, f.get(), "Request vượt hạn mức thanh toán phải trả 402 PAYMENT_FAILED");
        }
        pool.shutdown();

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(8, after.getAvailableSeats());

        Integer confirmedTickets = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' AND payment_ref IS NOT NULL",
                Integer.class, showtime.getId());
        assertEquals(12, confirmedTickets);
        assertEquals(initialSeats, after.getAvailableSeats() + confirmedTickets);
    }
}
