package com.bilel.objectos;

import java.util.Calendar;

/** One owned object in the inventory. Dates are epoch millis, 0 = unset. */
public class Item {
    public long id;
    public String name = "";
    public String brand = "";
    public String model = "";
    public String serial = "";
    public String category = "Other";
    public String room = "";
    public long purchaseDate;          // millis
    public double price;
    public String currency = "€";
    public int warrantyMonths;
    public int maintenanceMonths;      // interval, 0 = none
    public long lastMaintenance;       // millis
    public double resaleValue;
    public String manualUrl = "";
    public String notes = "";
    public String photoPath = "";      // app-private file
    public String ocrText = "";
    public long createdAt;

    public long warrantyEnd() {
        if (purchaseDate <= 0 || warrantyMonths <= 0) return 0;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(purchaseDate);
        c.add(Calendar.MONTH, warrantyMonths);
        return c.getTimeInMillis();
    }

    public long nextMaintenance() {
        if (maintenanceMonths <= 0) return 0;
        long base = lastMaintenance > 0 ? lastMaintenance : purchaseDate;
        if (base <= 0) return 0;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(base);
        c.add(Calendar.MONTH, maintenanceMonths);
        return c.getTimeInMillis();
    }

    /** Rough current value: resale estimate if set, else straight-line depreciation over 7 years. */
    public double currentValue(long now) {
        if (resaleValue > 0) return resaleValue;
        if (price <= 0) return 0;
        if (purchaseDate <= 0) return price;
        double years = Math.max(0, (now - purchaseDate) / (365.25 * 24 * 3600 * 1000.0));
        double factor = Math.max(0.1, 1.0 - years / 7.0);
        return price * factor;
    }

    /** Days until warranty ends; negative = expired, Long.MIN_VALUE = unknown. */
    public long warrantyDaysLeft(long now) {
        return InventoryInsights.warrantyDaysLeft(this, now);
    }

    public boolean warrantyExpiringSoon(long now) {
        long d = warrantyDaysLeft(now);
        return d >= 0 && d <= 90;
    }

    public boolean maintenanceOverdue(long now) {
        return InventoryInsights.maintenanceOverdue(this, now);
    }

    /** Age in years since purchase, 0 when purchase date is unset/future. */
    public double ageYears(long now) {
        if (purchaseDate <= 0 || now <= purchaseDate) return 0;
        return (now - purchaseDate) / (365.25 * 24 * 3600 * 1000.0);
    }

    public String displayName() {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        String s = (brand + " " + model).trim();
        return s.isEmpty() ? "Untitled item" : s;
    }
}
