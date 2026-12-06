package com.bookworm.bookstore.store.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "store_policies")
public class StorePolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id")
    private Store store;

    @Column(name = "cancellation_window_hours")
    private int cancellationWindowHours = 48;

    @Column(name = "return_window_days")
    private int returnWindowDays = 7;

    @Column(name = "free_delivery_threshold")
    private BigDecimal freeDeliveryThreshold = new BigDecimal("499.00");

    @Column(name = "tax_rate_percent")
    private BigDecimal taxRatePercent = new BigDecimal("5.00");

    @Column(name = "local_delivery_charge")
    private BigDecimal localDeliveryCharge = new BigDecimal("30.00");

    @Column(name = "regional_delivery_charge")
    private BigDecimal regionalDeliveryCharge = new BigDecimal("50.00");

    @Column(name = "national_delivery_charge")
    private BigDecimal nationalDeliveryCharge = new BigDecimal("80.00");

    @Column(name = "warehouse_pincode")
    private String warehousePincode = "560001";

    @Column(name = "points_earn_per_100")
    private int pointsEarnPer100 = 1;

    @Column(name = "point_value")
    private BigDecimal pointValue = new BigDecimal("1.00");

    @Column(name = "max_points_redeem_percent")
    private int maxPointsRedeemPercent = 20;

    @Column(name = "welcome_bonus_points")
    private int welcomeBonusPoints = 50;

    @Column(name = "max_qty_per_item")
    private int maxQtyPerItem = 10;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public StorePolicy() {
    }

    public Long getId() {
        return id;
    }

    public Store getStore() {
        return store;
    }

    public void setStore(Store store) {
        this.store = store;
    }

    public int getCancellationWindowHours() {
        return cancellationWindowHours;
    }

    public void setCancellationWindowHours(int cancellationWindowHours) {
        this.cancellationWindowHours = cancellationWindowHours;
    }

    public int getReturnWindowDays() {
        return returnWindowDays;
    }

    public void setReturnWindowDays(int returnWindowDays) {
        this.returnWindowDays = returnWindowDays;
    }

    public BigDecimal getFreeDeliveryThreshold() {
        return freeDeliveryThreshold;
    }

    public void setFreeDeliveryThreshold(BigDecimal freeDeliveryThreshold) {
        this.freeDeliveryThreshold = freeDeliveryThreshold;
    }

    public BigDecimal getTaxRatePercent() {
        return taxRatePercent;
    }

    public void setTaxRatePercent(BigDecimal taxRatePercent) {
        this.taxRatePercent = taxRatePercent;
    }

    public BigDecimal getLocalDeliveryCharge() {
        return localDeliveryCharge;
    }

    public void setLocalDeliveryCharge(BigDecimal localDeliveryCharge) {
        this.localDeliveryCharge = localDeliveryCharge;
    }

    public BigDecimal getRegionalDeliveryCharge() {
        return regionalDeliveryCharge;
    }

    public void setRegionalDeliveryCharge(BigDecimal regionalDeliveryCharge) {
        this.regionalDeliveryCharge = regionalDeliveryCharge;
    }

    public BigDecimal getNationalDeliveryCharge() {
        return nationalDeliveryCharge;
    }

    public void setNationalDeliveryCharge(BigDecimal nationalDeliveryCharge) {
        this.nationalDeliveryCharge = nationalDeliveryCharge;
    }

    public String getWarehousePincode() {
        return warehousePincode;
    }

    public void setWarehousePincode(String warehousePincode) {
        this.warehousePincode = warehousePincode;
    }

    public int getPointsEarnPer100() {
        return pointsEarnPer100;
    }

    public void setPointsEarnPer100(int pointsEarnPer100) {
        this.pointsEarnPer100 = pointsEarnPer100;
    }

    public BigDecimal getPointValue() {
        return pointValue;
    }

    public void setPointValue(BigDecimal pointValue) {
        this.pointValue = pointValue;
    }

    public int getMaxPointsRedeemPercent() {
        return maxPointsRedeemPercent;
    }

    public void setMaxPointsRedeemPercent(int maxPointsRedeemPercent) {
        this.maxPointsRedeemPercent = maxPointsRedeemPercent;
    }

    public int getWelcomeBonusPoints() {
        return welcomeBonusPoints;
    }

    public void setWelcomeBonusPoints(int welcomeBonusPoints) {
        this.welcomeBonusPoints = welcomeBonusPoints;
    }

    public int getMaxQtyPerItem() {
        return maxQtyPerItem;
    }

    public void setMaxQtyPerItem(int maxQtyPerItem) {
        this.maxQtyPerItem = maxQtyPerItem;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
