package vn.rikkei.cinemabox.showtime;

public record RoomResponse(
        Long id,
        String name,
        Integer totalSeats,
        long showtimeCount) {

        public RoomResponse(Long id, String name, Integer totalSeats) {
                this(id, name, totalSeats, 0L);
        }

        public static RoomResponse from(Room r) {
                return new RoomResponse(r.getId(), r.getName(), r.getTotalSeats(), 0L);
        }

        public static RoomResponse from(Room r, long showtimeCount) {
                return new RoomResponse(r.getId(), r.getName(), r.getTotalSeats(), showtimeCount);
        }

}
