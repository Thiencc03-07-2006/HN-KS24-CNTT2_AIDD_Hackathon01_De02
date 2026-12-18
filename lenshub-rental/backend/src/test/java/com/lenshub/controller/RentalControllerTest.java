package com.lenshub.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.lenshub.exception.GlobalExceptionHandler;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalExtensionRepository;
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
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class RentalControllerTest {
  private static final String TODAY = "2026-12-21";

  @Mock
  private RentalRepository rentalRepository;

  @Mock
  private DeviceRepository deviceRepository;

  @Mock
  private RentalExtensionRepository extensionRepository;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    ObjectMapper objectMapper = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    RentalService rentalService = new RentalService(rentalRepository, deviceRepository, extensionRepository, TODAY);
    mockMvc = MockMvcBuilders.standaloneSetup(new RentalController(rentalService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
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

  @Test
  void getRentalDetail_returnsFlatRentalIdInHistory() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(101L, cam, "2026-12-21", "2026-12-25", RentalStatus.RESERVED);
    RentalExtension ext = new RentalExtension();
    ext.setId(1L);
    ext.setRental(r);
    ext.setOldEndDate(LocalDate.parse("2026-12-23"));
    ext.setNewEndDate(LocalDate.parse("2026-12-25"));
    ext.setAddedDays(2);
    ext.setFee(600000);
    ext.setExtendedDate(LocalDate.parse(TODAY));
    when(rentalRepository.findById(101L)).thenReturn(Optional.of(r));
    when(extensionRepository.findByRentalIdOrderByIdAsc(101L)).thenReturn(List.of(ext));

    mockMvc.perform(get("/api/rentals/101"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rental.id").value(101))
        .andExpect(jsonPath("$.history[0].rentalId").value(101))
        .andExpect(jsonPath("$.history[0].rental").doesNotExist())
        .andExpect(jsonPath("$.history[0].fee").value(600000))
        .andExpect(jsonPath("$.history[0].extendedDate").value(TODAY));
  }

  @Test
  void extendRental_validPayload_returnsUpdatedRentalFeeAndHistory() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(101L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    java.util.List<RentalExtension> savedLogs = new java.util.ArrayList<>();
    when(rentalRepository.findDeviceIdById(101L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(10L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.save(any(RentalExtension.class))).thenAnswer(inv -> {
      RentalExtension log = inv.getArgument(0);
      log.setId(1L);
      savedLogs.add(log);
      return log;
    });
    when(extensionRepository.findByRentalIdOrderByIdAsc(101L)).thenAnswer(inv -> savedLogs);

    mockMvc.perform(post("/api/rentals/101/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-28\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(1380000))
        .andExpect(jsonPath("$.rental.extensionCount").value(1))
        .andExpect(jsonPath("$.rental.extensionFee").value(1380000))
        .andExpect(jsonPath("$.rental.endDate").value("2026-12-28"))
        .andExpect(jsonPath("$.history.length()").value(1))
        .andExpect(jsonPath("$.history[0].rentalId").value(101))
        .andExpect(jsonPath("$.history[0].fee").value(1380000))
        .andExpect(jsonPath("$.history[0].extendedDate").value(TODAY));
  }

  @Test
  void extendRental_notFoundWithEmptyBody_returnsNotFound() throws Exception {
    when(rentalRepository.findDeviceIdById(999L)).thenReturn(Optional.empty());

    mockMvc.perform(post("/api/rentals/999/extend"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Rental not found"));
  }

  @Test
  void extendRental_malformedJson_returnsBadRequest() throws Exception {
    mockMvc.perform(post("/api/rentals/101/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));
  }

  @Test
  void returnRental_malformedJson_returnsBadRequest() throws Exception {
    mockMvc.perform(post("/api/rentals/201/return")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));
  }

  @Test
  void returnRental_validWithDamageFee_returnsSettlementJson() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(201L, cam, "2026-12-16", "2026-12-19", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/rentals/201/return")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":100000}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rental.status").value("RETURNED"))
        .andExpect(jsonPath("$.rental.returnedDate").value(TODAY))
        .andExpect(jsonPath("$.rental.lateFee").value(300000))
        .andExpect(jsonPath("$.rental.damageFee").value(100000))
        .andExpect(jsonPath("$.rental.refundAmount").value(600000))
        .andExpect(jsonPath("$.rental.extraCharge").value(0));
  }

  @Test
  void returnRental_emptyBody_defaultsDamageFeeToZero() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(202L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/rentals/202/return"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rental.status").value("RETURNED"))
        .andExpect(jsonPath("$.rental.damageFee").value(0))
        .andExpect(jsonPath("$.rental.refundAmount").value(1000000));
  }

  @Test
  void returnRental_floatDamageFee_returnsBadRequest() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(203L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(203L)).thenReturn(Optional.of(r));

    mockMvc.perform(post("/api/rentals/203/return")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":100.0}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isString());
  }

  @Test
  void getReturnReport_routeTakesPrecedenceOverPathId() throws Exception {
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(
        RentalStatus.RETURNED, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-21")))
        .thenReturn(List.of());

    mockMvc.perform(get("/api/rentals/report")
            .param("from", "2026-12-01")
            .param("to", "2026-12-21"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.from").value("2026-12-01"))
        .andExpect(jsonPath("$.to").value("2026-12-21"))
        .andExpect(jsonPath("$.returnedCount").value(0))
        .andExpect(jsonPath("$.lateRate").value(0))
        .andExpect(jsonPath("$.revenue").value(0));
  }

  @Test
  void getReturnReport_missingParams_returnsBadRequest() throws Exception {
    mockMvc.perform(get("/api/rentals/report"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isString());
  }
}
