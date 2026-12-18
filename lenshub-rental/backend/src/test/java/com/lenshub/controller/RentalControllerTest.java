package com.lenshub.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lenshub.exception.GlobalExceptionHandler;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalRepository;
import com.lenshub.service.RentalService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class RentalControllerTest {
  private static final String TODAY = "2026-12-21";

  @Mock
  private RentalRepository rentalRepository;

  @Mock
  private DeviceRepository deviceRepository;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RentalService rentalService = new RentalService(rentalRepository, deviceRepository, TODAY);
    mockMvc = MockMvcBuilders.standaloneSetup(new RentalController(rentalService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  private Device device(Long id, DeviceCategory category, int dailyRate, int deposit) {
    Device d = new Device();
    d.setId(id);
    d.setName("Device " + id);
    d.setCategory(category);
    d.setDailyRate(dailyRate);
    d.setDeposit(deposit);
    return d;
  }

  private Rental rental(Long id, Device device, String start, String end, RentalStatus status) {
    Rental r = new Rental();
    r.setId(id);
    r.setDevice(device);
    r.setCustomerName("Customer " + id);
    r.setStartDate(LocalDate.parse(start));
    r.setEndDate(LocalDate.parse(end));
    r.setRentalFee(device.getDailyRate());
    r.setDeposit(device.getDeposit());
    r.setStatus(status);
    return r;
  }

  @Test
  void listRentals_filterByCamera_returnsOnlyCameras() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Device lens = device(20L, DeviceCategory.LENS, 150000, 600000);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(
        rental(101L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED),
        rental(102L, lens, "2026-12-21", "2026-12-23", RentalStatus.RESERVED)));

    mockMvc.perform(get("/api/rentals").param("category", "CAMERA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals.length()").value(1))
        .andExpect(jsonPath("$.rentals[0].id").value(101));
  }

  @Test
  void listRentals_filterByLensStatusAndDate_combinesAllFilters() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Device lens = device(20L, DeviceCategory.LENS, 150000, 600000);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(
        rental(101L, cam, "2026-12-19", "2026-12-22", RentalStatus.PICKED_UP),
        rental(102L, lens, "2026-12-20", "2026-12-22", RentalStatus.PICKED_UP),
        rental(103L, lens, "2026-12-20", "2026-12-22", RentalStatus.RESERVED),
        rental(104L, lens, "2026-12-23", "2026-12-25", RentalStatus.PICKED_UP)));

    mockMvc.perform(get("/api/rentals")
            .param("category", "LENS")
            .param("status", "PICKED_UP")
            .param("date", "2026-12-22"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals.length()").value(1))
        .andExpect(jsonPath("$.rentals[0].id").value(102));
  }

  @ParameterizedTest
  @ValueSource(strings = {"DRONE", "camera", "lens", "   "})
  void listRentals_invalidCategory_returnsBadRequest(String invalidCategory) throws Exception {
    mockMvc.perform(get("/api/rentals").param("category", invalidCategory))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid category filter"));
  }

  @Test
  void pickUpRental_valid_returnsOkWithPickedUpStatus() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(101L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    when(rentalRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/rentals/101/pickup"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rental.id").value(101))
        .andExpect(jsonPath("$.rental.status").value("PICKED_UP"));
  }

  @Test
  void pickUpRental_nonNumericId_returnsBadRequest() throws Exception {
    mockMvc.perform(post("/api/rentals/abc/pickup"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isString());
  }
}
