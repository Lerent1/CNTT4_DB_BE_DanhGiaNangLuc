package vn.rikkei.cinemabox.customer;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RoomAndCustomerApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void xemPhongChieu_coSuatChieu_khongSuatChieu_vaKhongTonTai() throws Exception {
        // Phòng 4 (Phòng IMAX) có 4 suất chiếu trong data.sql
        mvc.perform(get("/api/rooms/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Phòng IMAX"))
                .andExpect(jsonPath("$.totalSeats").value(150))
                .andExpect(jsonPath("$.showtimeCount").value(4));

        // Phòng mới chưa có suất chiếu nào -> showtimeCount = 0
        Room emptyRoom = new Room();
        emptyRoom.setName("Phòng Test Trống");
        emptyRoom.setTotalSeats(80);
        Room savedRoom = roomRepository.saveAndFlush(emptyRoom);

        mvc.perform(get("/api/rooms/" + savedRoom.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(savedRoom.getId()))
                .andExpect(jsonPath("$.name").value("Phòng Test Trống"))
                .andExpect(jsonPath("$.totalSeats").value(80))
                .andExpect(jsonPath("$.showtimeCount").value(0));

        // Phòng không tồn tại -> 404 NOT_FOUND
        mvc.perform(get("/api/rooms/99999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void taoVaXemKhachHang_hopLe_macDinhStandard_vaDocLaiDuoc() throws Exception {
        String body = """
                {
                  "fullName": "  Trần Thị Thu  ",
                  "email": "thu.tran.test@example.com",
                  "phone": "0912345678"
                }
                """;
        MvcResult res = mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran.test@example.com"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();

        long id = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/customers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("thu.tran.test@example.com"));

        mvc.perform(get("/api/customers/99999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void taoKhachHang_loiValidate_emailTrung_memberLevelLa_vaJsonHong() throws Exception {
        // fullName sau trim dưới 2 ký tự (" A "), email sai, phone sai, memberLevel lạ -> 400 VALIDATION_FAILED
        String badBody = """
                {
                  "fullName": " A ",
                  "email": "not-an-email",
                  "phone": "12345",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("fullName")))
                .andExpect(jsonPath("$.details[*].field", hasItem("email")))
                .andExpect(jsonPath("$.details[*].field", hasItem("phone")))
                .andExpect(jsonPath("$.details[*].field", hasItem("memberLevel")));

        // Email trùng với data.sql (an.nguyen@example.com) -> 409 CONFLICT
        String dupEmailBody = """
                {
                  "fullName": "Nguyễn Trùng Email",
                  "email": "an.nguyen@example.com"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupEmailBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // JSON hỏng -> 400 BAD_REQUEST
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void danhSachKhachHangPhanTrang_sapXepEmail_trangVuotQua_vaThamSoSai() throws Exception {
        // Mặc định page=0, size=8, sắp xếp email tăng dần
        MvcResult listRes = mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andReturn();

        JsonNode root = objectMapper.readTree(listRes.getResponse().getContentAsString());
        JsonNode content = root.get("content");
        assertTrue(content.size() > 1);
        for (int i = 1; i < content.size(); i++) {
            String prevEmail = content.get(i - 1).get("email").asText();
            String currEmail = content.get(i).get("email").asText();
            assertTrue(prevEmail.compareTo(currEmail) <= 0, "Danh sách phải sắp xếp email tăng dần");
        }
        long totalElements = root.get("totalElements").asLong();

        // Trang vượt quá -> 200 với content rỗng, totalElements vẫn đúng
        mvc.perform(get("/api/customers?page=99&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(totalElements));

        // page âm, size=0, size=31, page=abc -> 400 BAD_REQUEST
        mvc.perform(get("/api/customers?page=-1&size=8"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?page=0&size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?page=0&size=31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?page=abc&size=8"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
