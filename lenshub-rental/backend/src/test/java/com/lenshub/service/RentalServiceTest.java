package com.lenshub.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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

  private RentalService rentalService;

  @BeforeEach
  void setUp() {
    rentalService = new RentalService(rentalRepository, deviceRepository, TODAY);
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
}
