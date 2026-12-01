package vn.rikkei.cinemabox.common;

/** Ném ra khi dữ liệu duy nhất bị trùng (trả HTTP 409 CONFLICT). */
public class DuplicateException extends RuntimeException {

    public DuplicateException(String message) {
        super(message);
    }
}
