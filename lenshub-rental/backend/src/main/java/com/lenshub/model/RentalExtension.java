package com.lenshub.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(
    name = "rental_extensions",
    indexes = @Index(name = "idx_rental_extensions_rental_id", columnList = "rental_id"))
public class RentalExtension {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rental_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rental_extensions_rental"))
  private Rental rental;

  @Column(name = "old_end_date", nullable = false)
  private LocalDate oldEndDate;

  @Column(name = "new_end_date", nullable = false)
  private LocalDate newEndDate;

  @Column(name = "added_days", nullable = false)
  private int addedDays;

  @Column(nullable = false)
  private int fee;

  @Column(name = "extended_date", nullable = false)
  private LocalDate extendedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Rental getRental() { return rental; }
  public void setRental(Rental rental) { this.rental = rental; }

  @JsonProperty("rentalId")
  public Long getRentalId() {
    return rental != null ? rental.getId() : null;
  }

  public LocalDate getOldEndDate() { return oldEndDate; }
  public void setOldEndDate(LocalDate oldEndDate) { this.oldEndDate = oldEndDate; }

  public LocalDate getNewEndDate() { return newEndDate; }
  public void setNewEndDate(LocalDate newEndDate) { this.newEndDate = newEndDate; }

  public int getAddedDays() { return addedDays; }
  public void setAddedDays(int addedDays) { this.addedDays = addedDays; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getExtendedDate() { return extendedDate; }
  public void setExtendedDate(LocalDate extendedDate) { this.extendedDate = extendedDate; }
}
