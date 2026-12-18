package com.lenshub.service;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  public static final int MAX_EXTENSION_COUNT = 2;
  public static final int MAX_ADDED_DAYS = 7;
  public static final int FULL_PRICE_ADDED_DAYS = 3;
  public static final int HALF_RATE_LATE_DAYS = 2;
  private static final long EXTENSION_DISCOUNT_PERCENT = 80L;
  private static final long LATE_HALF_RATE_PERCENT = 50L;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final RentalExtensionRepository extensionRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      RentalExtensionRepository extensionRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
    this.extensionRepository = extensionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Both periods include their first and last day. */
  public static boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
    return !startA.isAfter(endB) && !startB.isAfter(endA);
  }

  public List<Device> listDevices() {
    return deviceRepository.findAllByOrderByIdAsc();
  }

  public List<Rental> listRentals(String statusFilter, String categoryFilter, String dateFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    DeviceCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try {
        category = DeviceCategory.valueOf(categoryFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category filter");
      }
    }
    LocalDate targetDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      targetDate = parseStrictDate(dateFilter, "date");
    }

    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (category != null) {
      final DeviceCategory targetCategory = category;
      rentals = rentals.stream().filter(r -> r.getDevice().getCategory() == targetCategory).toList();
    }
    if (targetDate != null) {
      final LocalDate filterDate = targetDate;
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(filterDate) && !r.getEndDate().isBefore(filterDate))
          .toList();
    }
    return rentals;
  }

  private boolean hasConflict(Long deviceId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

  static int toIntExactOrBadRequest(long value, String fieldName) {
    try {
      return Math.toIntExact(value);
    } catch (ArithmeticException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " exceeds supported VND range");
    }
  }

  @Transactional
  public Rental createRental(CreateRentalRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getDeviceId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId is required");
    }
    Device device = deviceRepository.findByIdForUpdate(request.getDeviceId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    LocalDate startDate = parseStrictDate(request.getStartDate(), "startDate");
    LocalDate endDate = parseStrictDate(request.getEndDate(), "endDate");
    if (startDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startDate cannot be in the past");
    }
    if (endDate.isBefore(startDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "endDate cannot be before startDate");
    }
    long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
    if (days > MAX_RENTAL_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A rental lasts at most 14 days");
    }
    if (hasConflict(device.getId(), startDate, endDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in this period");
    }

    Rental rental = new Rental();
    rental.setDevice(device);
    rental.setCustomerName(request.getCustomerName().trim());
    rental.setStartDate(startDate);
    rental.setEndDate(endDate);
    rental.setRentalFee(toIntExactOrBadRequest(days * (long) device.getDailyRate(), "rentalFee"));
    rental.setDeposit(device.getDeposit());
    rental.setStatus(RentalStatus.RESERVED);
    return rentalRepository.save(rental);
  }

  @Transactional
  public Rental pickUpRental(Long rentalId) {
    Rental rental = rentalRepository.findByIdForUpdate(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED rentals can be picked up");
    }
    LocalDate today = getToday();
    if (today.isBefore(rental.getStartDate()) || today.isAfter(rental.getEndDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed during the rental period");
    }
    rental.setStatus(RentalStatus.PICKED_UP);
    return rentalRepository.save(rental);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getRentalDetail(Long rentalId) {
    Rental rental = rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    List<RentalExtension> history = extensionRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", rental, "history", history);
  }

  static int calculateExtensionFee(int dailyRate, int addedDays) {
    int fullDays = Math.min(addedDays, FULL_PRICE_ADDED_DAYS);
    int discountDays = Math.max(0, addedDays - FULL_PRICE_ADDED_DAYS);
    long discountAmount = (discountDays * (long) dailyRate * EXTENSION_DISCOUNT_PERCENT + 50L) / 100L;
    long total = fullDays * (long) dailyRate + discountAmount;
    return toIntExactOrBadRequest(total, "extensionFee");
  }

  @Transactional
  public Map<String, Object> extendRental(Long rentalId, String rawNewEndDate) {
    // Query scalar deviceId first so Rental is never cached in Hibernate L1 before acquiring locks.
    Long deviceId = rentalRepository.findDeviceIdById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    // Lock Device before Rental to serialize bookings/extensions on the same device without deadlock.
    Device device = deviceRepository.findByIdForUpdate(deviceId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    Rental rental = rentalRepository.findByIdForUpdate(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (!rental.getDevice().getId().equals(deviceId)) {
      throw new ApiException(HttpStatus.CONFLICT, "Rental device changed; please retry");
    }

    if (rental.getStatus() != RentalStatus.RESERVED && rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED or PICKED_UP rentals can be extended");
    }
    LocalDate newEndDate = parseStrictDate(rawNewEndDate, "newEndDate");
    LocalDate oldEndDate = rental.getEndDate();
    if (!newEndDate.isAfter(oldEndDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newEndDate must be after the current endDate");
    }
    long addedDaysLong = ChronoUnit.DAYS.between(oldEndDate, newEndDate);
    if (addedDaysLong > MAX_ADDED_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One extension adds at most 7 days");
    }
    int addedDays = (int) addedDaysLong;
    LocalDate today = getToday();
    if (oldEndDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Rental is overdue; return it instead of extending");
    }
    if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");
    }

    LocalDate extraStart = oldEndDate.plusDays(1);
    // Locking read avoids InnoDB REPEATABLE READ snapshot skew from findDeviceIdById.
    boolean hasOverlap = rentalRepository.findByDeviceIdAndStatusInForUpdate(deviceId, ACTIVE_STATUSES).stream()
        .filter(other -> !other.getId().equals(rental.getId()))
        .anyMatch(other -> periodsOverlap(extraStart, newEndDate, other.getStartDate(), other.getEndDate()));
    if (hasOverlap) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is booked by another rental in the extra days");
    }

    int fee = calculateExtensionFee(device.getDailyRate(), addedDays);
    int updatedExtensionFee = toIntExactOrBadRequest((long) rental.getExtensionFee() + fee, "extensionFee");

    rental.setEndDate(newEndDate);
    rental.setExtensionCount(rental.getExtensionCount() + 1);
    rental.setExtensionFee(updatedExtensionFee);
    Rental saved = rentalRepository.save(rental);

    RentalExtension log = new RentalExtension();
    log.setRental(saved);
    log.setOldEndDate(oldEndDate);
    log.setNewEndDate(newEndDate);
    log.setAddedDays(addedDays);
    log.setFee(fee);
    log.setExtendedDate(today);
    extensionRepository.save(log);

    List<RentalExtension> history = extensionRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", saved, "fee", fee, "history", history);
  }

  static int parseDamageFee(JsonNode body) {
    if (body == null || body.isMissingNode() || body.isNull()) {
      return 0;
    }
    if (!body.isObject()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid JSON payload; expected an object");
    }
    JsonNode feeNode = body.get("damageFee");
    if (feeNode == null || feeNode.isNull()) {
      return 0;
    }
    if (!feeNode.isIntegralNumber()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    if (!feeNode.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee exceeds supported VND range");
    }
    int damageFee = feeNode.intValue();
    if (damageFee < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee cannot be negative");
    }
    return damageFee;
  }

  static int calculateLateFee(int dailyRate, int deposit, long lateDays) {
    if (lateDays <= 0) {
      return 0;
    }
    long halfRateDays = Math.min(lateDays, HALF_RATE_LATE_DAYS);
    long fullRateDays = Math.max(0L, lateDays - HALF_RATE_LATE_DAYS);
    long halfRateAmount = (halfRateDays * (long) dailyRate * LATE_HALF_RATE_PERCENT + 50L) / 100L;
    long rawLateFee = halfRateAmount + fullRateDays * (long) dailyRate;
    return toIntExactOrBadRequest(Math.min(rawLateFee, (long) deposit), "lateFee");
  }

  @Transactional
  public Rental returnRental(Long rentalId, JsonNode body) {
    Rental rental = rentalRepository.findByIdForUpdate(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
    if (rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PICKED_UP rentals can be returned");
    }
    int damageFee = parseDamageFee(body);
    LocalDate today = getToday();
    long lateDays = Math.max(0L, ChronoUnit.DAYS.between(rental.getEndDate(), today));
    int lateFee = calculateLateFee(rental.getDevice().getDailyRate(), rental.getDeposit(), lateDays);
    long totalCharge = (long) lateFee + (long) damageFee;
    long deposit = rental.getDeposit();
    int refundAmount = toIntExactOrBadRequest(Math.max(0L, deposit - totalCharge), "refundAmount");
    int extraCharge = toIntExactOrBadRequest(Math.max(0L, totalCharge - deposit), "extraCharge");

    // Early return policy (Spec §7): no rental fee refund for unused days; keep rentalFee/extensionFee/endDate intact.
    rental.setLateFee(lateFee);
    rental.setDamageFee(damageFee);
    rental.setRefundAmount(refundAmount);
    rental.setExtraCharge(extraCharge);
    rental.setStatus(RentalStatus.RETURNED);
    rental.setReturnedDate(today);
    return rentalRepository.save(rental);
  }

  public ReturnReportResponse getReturnReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from date cannot be after to date");
    }

    List<Rental> returned = rentalRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(
        RentalStatus.RETURNED, from, to);
    long returnedCount = returned.size();
    long lateCount = 0;
    long revenue = 0;
    for (Rental rental : returned) {
      if (rental.getReturnedDate() != null && rental.getReturnedDate().isAfter(rental.getEndDate())) {
        lateCount++;
      }
      revenue += (long) rental.getRentalFee()
          + (long) rental.getExtensionFee()
          + (long) rental.getLateFee()
          + (long) rental.getDamageFee();
    }
    int lateRate = returnedCount == 0
        ? 0
        : (int) ((lateCount * 200L + returnedCount) / (2L * returnedCount));
    return new ReturnReportResponse(
        from.toString(), to.toString(), returnedCount, lateCount, lateRate, revenue);
  }
}
