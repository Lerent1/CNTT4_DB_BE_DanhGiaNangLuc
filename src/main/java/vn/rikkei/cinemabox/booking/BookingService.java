package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;

/**
 * Điều phối đặt vé và huỷ vé.
 * Sử dụng khoá theo từng showtimeId trước khi mở transaction để tránh xung đột DB lock timeout
 * khi có nhiều request đồng thời vào cùng một suất chiếu, trong khi các suất chiếu khác vẫn chạy song song.
 */
@Service
public class BookingService {

    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();
    private final BookingTransactionService bookingTxService;

    public BookingService(BookingTransactionService bookingTxService) {
        this.bookingTxService = bookingTxService;
    }

    public BookingResponse createBooking(CreateBookingRequest req) {
        ReentrantLock lock = showtimeLocks.computeIfAbsent(req.showtimeId(), id -> new ReentrantLock(true));
        lock.lock();
        try {
            return bookingTxService.createBookingInTx(req);
        } finally {
            lock.unlock();
        }
    }

    public BookingResponse cancelBooking(Long bookingId) {
        return bookingTxService.cancelBookingInTx(bookingId);
    }
}
