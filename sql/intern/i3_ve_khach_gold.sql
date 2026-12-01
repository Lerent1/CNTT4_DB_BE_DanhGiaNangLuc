-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT b.booking_id, c.full_name, m.title, b.total_amount
FROM bookings b
JOIN customers c ON b.customer_id = c.customer_id
JOIN movies m ON b.movie_id = m.movie_id
WHERE b.status = 'CONFIRMED' AND c.membership_level = 'GOLD'
ORDER BY b.total_amount DESC, b.booking_id ASC;