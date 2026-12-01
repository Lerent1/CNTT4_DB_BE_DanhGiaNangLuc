package vn.rikkei.cinemabox.showtime;

import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional
public class RoomService {
    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    public RoomResponse getById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy id = " + id));
        return RoomResponse.from(room);
    }
}
