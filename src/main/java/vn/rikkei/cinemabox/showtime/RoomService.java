package vn.rikkei.cinemabox.showtime;

import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional
public class RoomService {
    private final RoomRepository roomRepository;
    private final ShowtimeRepository showtimeRepository;

    public RoomService(RoomRepository roomRepository) {
        this(roomRepository, null);
    }

    @Autowired
    public RoomService(RoomRepository roomRepository, ShowtimeRepository showtimeRepository) {
        this.roomRepository = roomRepository;
        this.showtimeRepository = showtimeRepository;
    }

    public RoomResponse getById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy id = " + id));
        long showtimeCount = showtimeRepository != null ? showtimeRepository.countByRoomId(id) : 0L;
        return RoomResponse.from(room, showtimeCount);
    }
}
