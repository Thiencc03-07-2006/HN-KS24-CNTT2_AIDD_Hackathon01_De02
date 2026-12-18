package com.lenshub.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.dto.ExtendRentalRequest;
import com.lenshub.dto.ReturnReportResponse;
import com.lenshub.model.Rental;
import com.lenshub.service.RentalService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rentals")
public class RentalController {
  private final RentalService rentalService;

  public RentalController(RentalService rentalService) {
    this.rentalService = rentalService;
  }

  @GetMapping
  public Map<String, List<Rental>> listRentals(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String date) {
    return Map.of("rentals", rentalService.listRentals(status, category, date));
  }

  @GetMapping("/report")
  public ReturnReportResponse getReturnReport(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return rentalService.getReturnReport(from, to);
  }

  @GetMapping("/{id}")
  public Map<String, Object> getRentalDetail(@PathVariable Long id) {
    return rentalService.getRentalDetail(id);
  }

  @PostMapping
  public ResponseEntity<Map<String, Rental>> createRental(@RequestBody CreateRentalRequest request) {
    Rental created = rentalService.createRental(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("rental", created));
  }

  @PostMapping("/{id}/pickup")
  public Map<String, Rental> pickUpRental(@PathVariable Long id) {
    return Map.of("rental", rentalService.pickUpRental(id));
  }

  @PostMapping("/{id}/extend")
  public Map<String, Object> extendRental(
      @PathVariable Long id,
      @RequestBody(required = false) ExtendRentalRequest request) {
    String newEndDate = request != null ? request.getNewEndDate() : null;
    return rentalService.extendRental(id, newEndDate);
  }

  @PostMapping("/{id}/return")
  public Map<String, Rental> returnRental(
      @PathVariable Long id,
      @RequestBody(required = false) JsonNode body) {
    return Map.of("rental", rentalService.returnRental(id, body));
  }
}
