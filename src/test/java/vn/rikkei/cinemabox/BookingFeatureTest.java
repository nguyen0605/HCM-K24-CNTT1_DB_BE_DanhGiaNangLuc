package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.movie.Movie;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingFeatureTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private MovieRepository movieRepository;

    private Showtime newShowtime(long price, int seats) {
        Movie movie = movieRepository.findById(1L).orElseThrow();
        Room room = new Room();
        room.setName("Test-" + UUID.randomUUID());
        room.setTotalSeats(seats);
        roomRepository.save(room);

        Showtime showtime = new Showtime();
        showtime.setMovie(movie);
        showtime.setRoom(room);
        showtime.setStartTime(LocalDateTime.now().plusDays(1));
        showtime.setPrice(price);
        showtime.setAvailableSeats(seats);
        return showtimeRepository.save(showtime);
    }

    private long countConfirmed(Long showtimeId) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtimeId))
                .filter(b -> "CONFIRMED".equals(b.getStatus()))
                .count();
    }

    @Test
    void taoVeThanhCong_traVe201_vaTruGhe() throws Exception {
        Showtime showtime = newShowtime(100000, 10);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":" + showtime.getId() + ",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(200000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        assertEquals(8, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void khachGold_duocGiam15PhanTram() throws Exception {
        Showtime showtime = newShowtime(100000, 10);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":" + showtime.getId() + ",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(170000));
    }

    @Test
    void quantityNgoaiKhoang_tra400() throws Exception {
        Showtime showtime = newShowtime(100000, 10);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":" + showtime.getId() + ",\"quantity\":9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void khongDuGhe_tra409_vaKhongDoiDuLieu() throws Exception {
        Showtime showtime = newShowtime(100000, 3);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":" + showtime.getId() + ",\"quantity\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(3, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, countConfirmed(showtime.getId()));
    }

    @Test
    void thanhToanThatBai_tra402_vaHoanTacDuLieu() throws Exception {
        Showtime showtime = newShowtime(1200000, 5);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":" + showtime.getId() + ",\"quantity\":1}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertEquals(5, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, countConfirmed(showtime.getId()));
    }

    @Test
    void huyVe_traGheVaCancelled() throws Exception {
        Showtime showtime = newShowtime(100000, 10);
        Long bookingId;
        try {
            bookingId = bookingService.create(new CreateBookingRequest(2L, showtime.getId(), 2)).id();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        assertEquals(8, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void huyVeDaHuy_tra409() throws Exception {
        Showtime showtime = newShowtime(100000, 10);
        Long bookingId = bookingService.create(new CreateBookingRequest(2L, showtime.getId(), 1)).id();
        bookingService.cancel(bookingId);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void xemChiTietVe_traDuBayTruong() throws Exception {
        mvc.perform(get("/api/bookings/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.customerName").isNotEmpty())
                .andExpect(jsonPath("$.movieTitle").isNotEmpty())
                .andExpect(jsonPath("$.startTime").isNotEmpty())
                .andExpect(jsonPath("$.quantity").isNumber())
                .andExpect(jsonPath("$.totalAmount").isNumber())
                .andExpect(jsonPath("$.status").isNotEmpty());
    }

    @Test
    void xemChiTietKhongTonTai_tra404() throws Exception {
        mvc.perform(get("/api/bookings/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void dongThoi_khongBanVuotSoGhe() throws Exception {
        int seats = 5;
        Showtime showtime = newShowtime(100000, seats);
        int requests = 10;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            tasks.add(() -> {
                try {
                    bookingService.create(new CreateBookingRequest(2L, showtime.getId(), 1));
                    return true;
                } catch (RuntimeException ex) {
                    return false;
                }
            });
        }
        List<Future<Boolean>> futures = pool.invokeAll(tasks);
        pool.shutdown();

        int success = 0;
        for (Future<Boolean> f : futures) {
            if (f.get()) {
                success++;
            }
        }

        assertEquals(seats, success);
        assertEquals(0, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
        assertEquals(seats, countConfirmed(showtime.getId()));
        List<Booking> confirmed = bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtime.getId()))
                .filter(b -> "CONFIRMED".equals(b.getStatus()))
                .toList();
        assertTrue(confirmed.stream().allMatch(b -> b.getPaymentRef() != null && !b.getPaymentRef().isBlank()));
        assertNotNull(confirmed);
    }
}
