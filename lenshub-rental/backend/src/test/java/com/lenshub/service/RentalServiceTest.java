package com.lenshub.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.dto.ReturnReportResponse;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalExtensionRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class RentalServiceTest {
  private static final String TODAY = "2026-12-21";

  @Mock
  private RentalRepository rentalRepository;

  @Mock
  private DeviceRepository deviceRepository;

  @Mock
  private RentalExtensionRepository extensionRepository;

  private RentalService rentalService;

  @BeforeEach
  void setUp() {
    rentalService = new RentalService(rentalRepository, deviceRepository, extensionRepository, TODAY);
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

  private Rental rental(
      Long id,
      Device device,
      String startDate,
      String endDate,
      RentalStatus status) {
    Rental r = new Rental();
    r.setId(id);
    r.setDevice(device);
    r.setCustomerName("Customer " + id);
    r.setStartDate(LocalDate.parse(startDate));
    r.setEndDate(LocalDate.parse(endDate));
    r.setRentalFee(device.getDailyRate());
    r.setDeposit(device.getDeposit());
    r.setStatus(status);
    return r;
  }

  @Test
  void listRentals_dateEqualsEndDate_includesRental() {
    Device cam = device(10L, DeviceCategory.CAMERA, 250000, 800000);
    Rental endingOnTarget = rental(101L, cam, "2026-12-19", "2026-12-22", RentalStatus.PICKED_UP);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(endingOnTarget));

    List<Rental> result = rentalService.listRentals(null, null, "2026-12-22");

    assertEquals(List.of(101L), result.stream().map(Rental::getId).toList());
  }

  @Test
  void listRentals_dateEqualsStartDate_includesRental() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental startingOnTarget = rental(102L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(startingOnTarget));

    List<Rental> result = rentalService.listRentals(null, null, "2026-12-21");

    assertEquals(List.of(102L), result.stream().map(Rental::getId).toList());
  }

  @Test
  void listRentals_singleDayRentalMatchingDate_includesRental() {
    Device lens = device(20L, DeviceCategory.LENS, 150000, 500000);
    Rental oneDay = rental(103L, lens, "2026-12-22", "2026-12-22", RentalStatus.RESERVED);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(oneDay));

    List<Rental> result = rentalService.listRentals(null, null, "2026-12-22");

    assertEquals(List.of(103L), result.stream().map(Rental::getId).toList());
  }

  @Test
  void listRentals_dateOutsidePeriod_excludesRental() {
    Device cam = device(10L, DeviceCategory.CAMERA, 250000, 800000);
    Rental active = rental(104L, cam, "2026-12-19", "2026-12-22", RentalStatus.PICKED_UP);
    when(rentalRepository.findAllByOrderByIdAsc()).thenReturn(List.of(active));

    List<Rental> result = rentalService.listRentals(null, null, "2026-12-23");

    assertEquals(List.of(), result);
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-13-01", "2026-02-29", "2026-04-31", "2026-12-5", "abc", "   "})
  void listRentals_invalidDate_throwsBadRequest(String invalidDate) {
    ApiException ex = assertThrows(ApiException.class, () -> rentalService.listRentals(null, null, invalidDate));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void pickUpRental_reservedOnStartDate_transitionsToPickedUp() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(101L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    when(rentalRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental updated = rentalService.pickUpRental(101L);

    assertEquals(RentalStatus.PICKED_UP, updated.getStatus());
    verify(rentalRepository).findByIdForUpdate(101L);
    verify(rentalRepository).save(r);
  }

  @Test
  void pickUpRental_reservedOnEndDate_transitionsToPickedUp() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(102L, cam, "2026-12-19", "2026-12-21", RentalStatus.RESERVED);
    when(rentalRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental updated = rentalService.pickUpRental(102L);

    assertEquals(RentalStatus.PICKED_UP, updated.getStatus());
  }

  @Test
  void pickUpRental_notFound_throwsNotFound() {
    when(rentalRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.pickUpRental(999L));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @ParameterizedTest
  @EnumSource(value = RentalStatus.class, names = {"PICKED_UP", "RETURNED", "CANCELLED"})
  void pickUpRental_wrongStatus_throwsConflict(RentalStatus status) {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(103L, cam, "2026-12-20", "2026-12-22", status);
    when(rentalRepository.findByIdForUpdate(103L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.pickUpRental(103L));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @Test
  void pickUpRental_beforeStartDate_throwsConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(104L, cam, "2026-12-22", "2026-12-24", RentalStatus.RESERVED);
    when(rentalRepository.findByIdForUpdate(104L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.pickUpRental(104L));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @Test
  void pickUpRental_afterEndDate_throwsConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(105L, cam, "2026-12-18", "2026-12-20", RentalStatus.RESERVED);
    when(rentalRepository.findByIdForUpdate(105L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.pickUpRental(105L));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @Test
  void createRental_feeOverflowsInt_throwsBadRequest() {
    Device pricey = device(30L, DeviceCategory.CAMERA, 1_500_000_000, 500_000);
    when(deviceRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(pricey));
    when(rentalRepository.findByDeviceIdAndStatusIn(30L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of());

    CreateRentalRequest req = new CreateRentalRequest();
    req.setDeviceId(30L);
    req.setCustomerName("Overflow Test");
    req.setStartDate("2026-12-21");
    req.setEndDate("2026-12-22");

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.createRental(req));

    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @Test
  void createRental_valid_locksDeviceAndComputesRentalFee() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByDeviceIdAndStatusIn(10L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of());
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    CreateRentalRequest req = new CreateRentalRequest();
    req.setDeviceId(10L);
    req.setCustomerName("  Alice  ");
    req.setStartDate("2026-12-21");
    req.setEndDate("2026-12-23");

    Rental created = rentalService.createRental(req);

    assertEquals(900000, created.getRentalFee());
    assertEquals(1000000, created.getDeposit());
    assertEquals("Alice", created.getCustomerName());
    assertEquals(RentalStatus.RESERVED, created.getStatus());
    verify(deviceRepository).findByIdForUpdate(10L);
  }

  @Test
  void createRental_deviceNotFound_throwsNotFound() {
    when(deviceRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    CreateRentalRequest req = new CreateRentalRequest();
    req.setDeviceId(999L);
    req.setCustomerName("Alice");
    req.setStartDate("2026-12-21");
    req.setEndDate("2026-12-22");

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.createRental(req));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @ParameterizedTest
  @CsvSource({
    "300000, 1, 300000",
    "300000, 3, 900000",
    "300000, 4, 1140000",
    "300000, 5, 1380000",
    "300000, 7, 1860000",
    "100001, 4, 380004",
    "100001, 5, 460005",
    "100002, 5, 460009"
  })
  void calculateExtensionFee_usesTieredRateWithHalfUpIntegerRounding(
      int dailyRate, int addedDays, int expectedFee) {
    assertEquals(expectedFee, RentalService.calculateExtensionFee(dailyRate, addedDays));
  }

  @Test
  void extendRental_validFiveDays_locksDeviceThenRentalUpdatesAndLogsHistory() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(101L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    when(rentalRepository.findDeviceIdById(101L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(10L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.save(any(RentalExtension.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.findByRentalIdOrderByIdAsc(101L)).thenReturn(List.of());

    Map<String, Object> result = rentalService.extendRental(101L, "2026-12-28");

    assertEquals(1380000, result.get("fee"));
    assertEquals(LocalDate.parse("2026-12-28"), r.getEndDate());
    assertEquals(1, r.getExtensionCount());
    assertEquals(1380000, r.getExtensionFee());

    verify(rentalRepository, never()).findById(any());
    InOrder order = inOrder(deviceRepository, rentalRepository);
    order.verify(deviceRepository).findByIdForUpdate(10L);
    order.verify(rentalRepository).findByIdForUpdate(101L);

    ArgumentCaptor<RentalExtension> logCaptor = ArgumentCaptor.forClass(RentalExtension.class);
    verify(extensionRepository).save(logCaptor.capture());
    RentalExtension savedLog = logCaptor.getValue();
    assertEquals(101L, savedLog.getRentalId());
    assertEquals(LocalDate.parse("2026-12-23"), savedLog.getOldEndDate());
    assertEquals(LocalDate.parse("2026-12-28"), savedLog.getNewEndDate());
    assertEquals(5, savedLog.getAddedDays());
    assertEquals(1380000, savedLog.getFee());
    assertEquals(LocalDate.parse(TODAY), savedLog.getExtendedDate());
  }

  @Test
  void extendRental_secondExtensionEndingToday_succeeds() {
    Device lens = device(20L, DeviceCategory.LENS, 150000, 600000);
    Rental r = rental(102L, lens, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    r.setExtensionCount(1);
    r.setExtensionFee(150000);
    when(rentalRepository.findDeviceIdById(102L)).thenReturn(Optional.of(20L));
    when(deviceRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(lens));
    when(rentalRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(20L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.save(any(RentalExtension.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.findByRentalIdOrderByIdAsc(102L)).thenReturn(List.of());

    Map<String, Object> result = rentalService.extendRental(102L, "2026-12-22");

    assertEquals(150000, result.get("fee"));
    assertEquals(2, r.getExtensionCount());
    assertEquals(300000, r.getExtensionFee());
  }

  @Test
  void extendRental_thirdExtension_throwsConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 250000, 800000);
    Rental r = rental(103L, cam, "2026-12-26", "2026-12-29", RentalStatus.RESERVED);
    r.setExtensionCount(2);
    when(rentalRepository.findDeviceIdById(103L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(103L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(103L, "2026-12-30"));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(extensionRepository, never()).save(any());
  }

  @Test
  void extendRental_otherActiveRentalStartsOnNewEndDate_throwsConflict() {
    Device lens = device(20L, DeviceCategory.LENS, 150000, 600000);
    Rental r = rental(104L, lens, "2026-12-23", "2026-12-25", RentalStatus.RESERVED);
    Rental nextBooking = rental(105L, lens, "2026-12-28", "2026-12-30", RentalStatus.RESERVED);
    when(rentalRepository.findDeviceIdById(104L)).thenReturn(Optional.of(20L));
    when(deviceRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(lens));
    when(rentalRepository.findByIdForUpdate(104L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(20L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r, nextBooking));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(104L, "2026-12-28"));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(extensionRepository, never()).save(any());
  }

  @Test
  void extendRental_adjacentActiveRentalStartsDayAfterNewEndDate_succeeds() {
    Device lens = device(20L, DeviceCategory.LENS, 150000, 600000);
    Rental r = rental(104L, lens, "2026-12-23", "2026-12-25", RentalStatus.RESERVED);
    Rental nextBooking = rental(105L, lens, "2026-12-28", "2026-12-30", RentalStatus.RESERVED);
    when(rentalRepository.findDeviceIdById(104L)).thenReturn(Optional.of(20L));
    when(deviceRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(lens));
    when(rentalRepository.findByIdForUpdate(104L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(20L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r, nextBooking));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.save(any(RentalExtension.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.findByRentalIdOrderByIdAsc(104L)).thenReturn(List.of());

    Map<String, Object> result = rentalService.extendRental(104L, "2026-12-27");

    assertEquals(300000, result.get("fee"));
    assertEquals(LocalDate.parse("2026-12-27"), r.getEndDate());
  }

  @Test
  void extendRental_overlappingCancelledRentalIgnored_succeeds() {
    Device lens = device(20L, DeviceCategory.LENS, 120000, 500000);
    Rental r = rental(106L, lens, "2026-12-20", "2026-12-22", RentalStatus.PICKED_UP);
    // Repository filters to ACTIVE_STATUSES (RESERVED, PICKED_UP), so cancelled rentals are excluded.
    when(rentalRepository.findDeviceIdById(106L)).thenReturn(Optional.of(20L));
    when(deviceRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(lens));
    when(rentalRepository.findByIdForUpdate(106L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(20L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.save(any(RentalExtension.class))).thenAnswer(inv -> inv.getArgument(0));
    when(extensionRepository.findByRentalIdOrderByIdAsc(106L)).thenReturn(List.of());

    Map<String, Object> result = rentalService.extendRental(106L, "2026-12-25");

    assertEquals(360000, result.get("fee"));
    verify(rentalRepository).findByDeviceIdAndStatusInForUpdate(20L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP));
  }

  @Test
  void extendRental_overdueRental_throwsConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(107L, cam, "2026-12-16", "2026-12-20", RentalStatus.PICKED_UP);
    when(rentalRepository.findDeviceIdById(107L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(107L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(107L, "2026-12-22"));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @ParameterizedTest
  @EnumSource(value = RentalStatus.class, names = {"RETURNED", "CANCELLED"})
  void extendRental_nonExtendableStatus_throwsConflictEvenWithoutDate(RentalStatus status) {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(108L, cam, "2026-12-21", "2026-12-23", status);
    when(rentalRepository.findDeviceIdById(108L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(108L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(108L, null));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-12-23", "2026-12-22", "2026-12-31", "2026-13-01", "2026-02-29", "2026-12-5", ""})
  void extendRental_invalidOrOutOfRangeNewEndDate_throwsBadRequest(String badDate) {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(109L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    when(rentalRepository.findDeviceIdById(109L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(109L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(109L, badDate));

    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void extendRental_notFound_throwsNotFound() {
    when(rentalRepository.findDeviceIdById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(999L, null));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void getRentalDetail_notFound_throwsNotFound() {
    when(rentalRepository.findById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.getRentalDetail(999L));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  private final ObjectMapper objectMapper = new ObjectMapper();

  @ParameterizedTest
  @CsvSource({
    "150000, 600000, 0, 0",
    "150000, 600000, 1, 75000",
    "150000, 600000, 2, 150000",
    "120000, 500000, 3, 240000",
    "350000, 1200000, 5, 1200000",
    "100000, 400000, 8, 400000",
    "100001, 500000, 1, 50001",
    "100001, 500000, 2, 100001"
  })
  void calculateLateFee_appliesTieredRateAndCapsAtDeposit(
      int dailyRate, int deposit, long lateDays, int expectedFee) {
    assertEquals(expectedFee, RentalService.calculateLateFee(dailyRate, deposit, lateDays));
  }

  @Test
  void returnRental_onDueDateWithoutBody_refundsFullDeposit() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(201L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    r.setRentalFee(900000);
    when(rentalRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(201L, null);

    assertEquals(RentalStatus.RETURNED, saved.getStatus());
    assertEquals(LocalDate.parse(TODAY), saved.getReturnedDate());
    assertEquals(0, saved.getLateFee());
    assertEquals(0, saved.getDamageFee());
    assertEquals(1000000, saved.getRefundAmount());
    assertEquals(0, saved.getExtraCharge());
  }

  @Test
  void returnRental_earlyReturn_keepsRentalFeeUnchangedAndRefundsDeposit() throws Exception {
    Device lens = device(20L, DeviceCategory.LENS, 100000, 400000);
    Rental r = rental(202L, lens, "2026-12-18", "2026-12-23", RentalStatus.PICKED_UP);
    r.setRentalFee(600000);
    r.setExtensionFee(0);
    when(rentalRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(202L, objectMapper.readTree("{}"));

    assertEquals(RentalStatus.RETURNED, saved.getStatus());
    assertEquals(LocalDate.parse("2026-12-21"), saved.getReturnedDate());
    assertEquals(LocalDate.parse("2026-12-18"), saved.getStartDate());
    assertEquals(LocalDate.parse("2026-12-23"), saved.getEndDate());
    assertEquals(600000, saved.getRentalFee());
    assertEquals(0, saved.getLateFee());
    assertEquals(0, saved.getDamageFee());
    assertEquals(400000, saved.getRefundAmount());
    assertEquals(0, saved.getExtraCharge());
  }

  @Test
  void returnRental_lateTwoDaysWithDamageFee_computesRefund() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(203L, cam, "2026-12-16", "2026-12-19", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(203L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(203L, objectMapper.readTree("{\"damageFee\":100000}"));

    assertEquals(300000, saved.getLateFee());
    assertEquals(100000, saved.getDamageFee());
    assertEquals(600000, saved.getRefundAmount());
    assertEquals(0, saved.getExtraCharge());
  }

  @Test
  void returnRental_totalChargeEqualsDeposit_setsBothRefundAndExtraZero() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 350000, 1200000);
    Rental r = rental(204L, cam, "2026-12-12", "2026-12-16", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(204L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(204L, objectMapper.readTree("{\"damageFee\":null}"));

    assertEquals(1200000, saved.getLateFee());
    assertEquals(0, saved.getDamageFee());
    assertEquals(0, saved.getRefundAmount());
    assertEquals(0, saved.getExtraCharge());
  }

  @Test
  void returnRental_lateCappedPlusDamageExceedsDeposit_computesExtraCharge() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 350000, 1200000);
    Rental r = rental(205L, cam, "2026-12-12", "2026-12-16", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(205L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(205L, objectMapper.readTree("{\"damageFee\":250000}"));

    assertEquals(1200000, saved.getLateFee());
    assertEquals(250000, saved.getDamageFee());
    assertEquals(0, saved.getRefundAmount());
    assertEquals(250000, saved.getExtraCharge());
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "{\"damageFee\":-1}",
    "{\"damageFee\":100.5}",
    "{\"damageFee\":100.0}",
    "{\"damageFee\":\"100\"}",
    "{\"damageFee\":\"abc\"}",
    "{\"damageFee\":true}",
    "{\"damageFee\":[]}",
    "{\"damageFee\":999999999999}",
    "[]"
  })
  void returnRental_invalidDamageFeePayload_throwsBadRequest(String json) throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(206L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(206L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(
        ApiException.class,
        () -> rentalService.returnRental(206L, objectMapper.readTree(json)));

    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @ParameterizedTest
  @EnumSource(value = RentalStatus.class, names = {"RESERVED", "RETURNED", "CANCELLED"})
  void returnRental_nonPickedUpStatus_throwsConflict(RentalStatus status) {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(207L, cam, "2026-12-19", "2026-12-21", status);
    when(rentalRepository.findByIdForUpdate(207L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.returnRental(207L, null));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(rentalRepository, never()).save(any());
  }

  @Test
  void returnRental_notFound_throwsNotFound() {
    when(rentalRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.returnRental(999L, null));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void afterReturned_pickupExtendAndReturnAllThrowConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(208L, cam, "2026-12-19", "2026-12-21", RentalStatus.RETURNED);
    when(rentalRepository.findDeviceIdById(208L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(208L)).thenReturn(Optional.of(r));

    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> rentalService.pickUpRental(208L)).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> rentalService.extendRental(208L, "2026-12-22")).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> rentalService.returnRental(208L, null)).getStatus());
  }

  private Rental returnedRental(
      Long id,
      Device device,
      String endDate,
      String returnedDate,
      int rentalFee,
      int extensionFee,
      int lateFee,
      int damageFee) {
    Rental r = rental(id, device, "2026-12-01", endDate, RentalStatus.RETURNED);
    r.setReturnedDate(LocalDate.parse(returnedDate));
    r.setRentalFee(rentalFee);
    r.setExtensionFee(extensionFee);
    r.setLateFee(lateFee);
    r.setDamageFee(damageFee);
    return r;
  }

  @Test
  void getReturnReport_sampleRange_computesCountLateRateAndRevenue() {
    Device cam1 = device(1L, DeviceCategory.CAMERA, 300000, 1000000);
    Device lens4 = device(4L, DeviceCategory.LENS, 150000, 600000);
    Device lens5 = device(5L, DeviceCategory.LENS, 120000, 500000);
    Device cam2 = device(2L, DeviceCategory.CAMERA, 350000, 1200000);
    Device lens6 = device(6L, DeviceCategory.LENS, 100000, 400000);
    LocalDate from = LocalDate.parse("2026-12-01");
    LocalDate to = LocalDate.parse("2026-12-21");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, from, to))
        .thenReturn(List.of(
            returnedRental(13L, cam1, "2026-12-10", "2026-12-10", 900000, 0, 0, 0),
            returnedRental(14L, lens4, "2026-12-14", "2026-12-16", 450000, 0, 150000, 0),
            returnedRental(15L, lens5, "2026-12-15", "2026-12-18", 240000, 120000, 240000, 80000),
            returnedRental(16L, cam2, "2026-12-04", "2026-12-04", 1400000, 0, 0, 0),
            returnedRental(17L, lens6, "2026-12-12", "2026-12-20", 300000, 0, 400000, 0)));

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-01", "2026-12-21");

    assertEquals("2026-12-01", report.getFrom());
    assertEquals("2026-12-21", report.getTo());
    assertEquals(5, report.getReturnedCount());
    assertEquals(3, report.getLateCount());
    assertEquals(60, report.getLateRate());
    assertEquals(4280000L, report.getRevenue());
  }

  @Test
  void getReturnReport_emptyRange_returnsAllZeros() {
    LocalDate day = LocalDate.parse("2026-12-05");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, day, day))
        .thenReturn(List.of());

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-05", "2026-12-05");

    assertEquals(0, report.getReturnedCount());
    assertEquals(0, report.getLateCount());
    assertEquals(0, report.getLateRate());
    assertEquals(0L, report.getRevenue());
  }

  @Test
  void getReturnReport_oneThirdLate_roundsDownTo33() {
    Device cam = device(1L, DeviceCategory.CAMERA, 300000, 1000000);
    LocalDate from = LocalDate.parse("2026-12-01");
    LocalDate to = LocalDate.parse("2026-12-10");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, from, to))
        .thenReturn(List.of(
            returnedRental(1L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(2L, cam, "2026-12-03", "2026-12-03", 300000, 0, 0, 0),
            returnedRental(3L, cam, "2026-12-04", "2026-12-05", 300000, 0, 150000, 0)));

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-01", "2026-12-10");

    assertEquals(33, report.getLateRate());
  }

  @Test
  void getReturnReport_twoThirdsLate_roundsUpTo67() {
    Device cam = device(1L, DeviceCategory.CAMERA, 300000, 1000000);
    LocalDate from = LocalDate.parse("2026-12-01");
    LocalDate to = LocalDate.parse("2026-12-10");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, from, to))
        .thenReturn(List.of(
            returnedRental(1L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(2L, cam, "2026-12-03", "2026-12-04", 300000, 0, 150000, 0),
            returnedRental(3L, cam, "2026-12-04", "2026-12-05", 300000, 0, 150000, 0)));

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-01", "2026-12-10");

    assertEquals(67, report.getLateRate());
  }

  @Test
  void getReturnReport_halfLate_roundsHalfUpTo50AndHandlesLargeRevenueSum() {
    Device cam = device(1L, DeviceCategory.CAMERA, 1_000_000_000, 1_000_000_000);
    LocalDate from = LocalDate.parse("2026-12-01");
    LocalDate to = LocalDate.parse("2026-12-10");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, from, to))
        .thenReturn(List.of(
            returnedRental(1L, cam, "2026-12-02", "2026-12-02", 1_500_000_000, 0, 0, 0),
            returnedRental(2L, cam, "2026-12-03", "2026-12-04", 1_500_000_000, 0, 0, 0)));

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-01", "2026-12-10");

    assertEquals(50, report.getLateRate());
    assertEquals(3_000_000_000L, report.getRevenue());
  }

  @ParameterizedTest
  @CsvSource({
    ", 2026-12-21",
    "2026-12-01, ",
    "'', 2026-12-21",
    "2026-13-01, 2026-12-21",
    "2026-12-01, 2026-02-29",
    "2026-12-22, 2026-12-21"
  })
  void getReturnReport_invalidParams_throwsBadRequest(String from, String to) {
    ApiException ex = assertThrows(ApiException.class, () -> rentalService.getReturnReport(from, to));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @ParameterizedTest
  @ValueSource(strings = {"BAD", "reserved", "   "})
  void listRentals_invalidStatus_throwsBadRequest(String invalidStatus) {
    ApiException ex = assertThrows(ApiException.class, () -> rentalService.listRentals(invalidStatus, null, null));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createRental_overlappingActiveRental_throwsConflict() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental existing = rental(50L, cam, "2026-12-23", "2026-12-25", RentalStatus.RESERVED);
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByDeviceIdAndStatusIn(10L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(existing));

    CreateRentalRequest req = new CreateRentalRequest();
    req.setDeviceId(10L);
    req.setCustomerName("Overlap");
    req.setStartDate("2026-12-21");
    req.setEndDate("2026-12-23");

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.createRental(req));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-20, 2026-12-22",
    "2026-12-25, 2026-12-24",
    "2026-12-21, 2027-01-04"
  })
  void createRental_invalidDateRules_throwsBadRequest(String start, String end) {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));

    CreateRentalRequest req = new CreateRentalRequest();
    req.setDeviceId(10L);
    req.setCustomerName("Date Check");
    req.setStartDate(start);
    req.setEndDate(end);

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.createRental(req));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void extendRental_extensionFeeTotalOverflow_throwsBadRequest() {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(110L, cam, "2026-12-21", "2026-12-23", RentalStatus.RESERVED);
    r.setExtensionFee(Integer.MAX_VALUE - 10);
    when(rentalRepository.findDeviceIdById(110L)).thenReturn(Optional.of(10L));
    when(deviceRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cam));
    when(rentalRepository.findByIdForUpdate(110L)).thenReturn(Optional.of(r));
    when(rentalRepository.findByDeviceIdAndStatusInForUpdate(10L, List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP)))
        .thenReturn(List.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.extendRental(110L, "2026-12-24"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    verify(extensionRepository, never()).save(any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"\"abc\"", "123", "true", "{\"damageFee\":{}}", "{\"damageFee\":2147483648}"})
  void returnRental_nonObjectOrInvalidDamageFee_throwsBadRequest(String json) throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(210L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(210L)).thenReturn(Optional.of(r));

    ApiException ex = assertThrows(ApiException.class, () -> rentalService.returnRental(210L, objectMapper.readTree(json)));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void returnRental_maxIntDamageFee_succeeds() throws Exception {
    Device cam = device(10L, DeviceCategory.CAMERA, 300000, 1000000);
    Rental r = rental(211L, cam, "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP);
    when(rentalRepository.findByIdForUpdate(211L)).thenReturn(Optional.of(r));
    when(rentalRepository.save(any(Rental.class))).thenAnswer(inv -> inv.getArgument(0));

    Rental saved = rentalService.returnRental(211L, objectMapper.readTree("{\"damageFee\":2147483647}"));
    assertEquals(Integer.MAX_VALUE, saved.getDamageFee());
    assertEquals(Integer.MAX_VALUE - 1000000, saved.getExtraCharge());
  }

  @Test
  void getReturnReport_oneEighthLate_roundsHalfUpTo13() {
    Device cam = device(1L, DeviceCategory.CAMERA, 300000, 1000000);
    LocalDate from = LocalDate.parse("2026-12-01");
    LocalDate to = LocalDate.parse("2026-12-10");
    when(rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus.RETURNED, from, to))
        .thenReturn(List.of(
            returnedRental(1L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(2L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(3L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(4L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(5L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(6L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(7L, cam, "2026-12-02", "2026-12-02", 300000, 0, 0, 0),
            returnedRental(8L, cam, "2026-12-02", "2026-12-03", 300000, 0, 150000, 0)));

    ReturnReportResponse report = rentalService.getReturnReport("2026-12-01", "2026-12-10");

    assertEquals(13, report.getLateRate());
  }
}
