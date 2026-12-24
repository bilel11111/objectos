package com.bilel.objectos;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Plain-JVM tests for InventoryInsights + Item helpers: run via ./run-tests.sh */
public class InventoryInsightsTest {
    static int passed = 0;
    static final long NOW = 1767225600000L; // 2026-01-01 UTC
    static final long DAY = 86400000L;

    static void check(String name, boolean cond) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
        System.out.println("ok - " + name);
    }

    static Item full() {
        Item i = new Item();
        i.name = "Washer"; i.brand = "Samsung"; i.model = "WW90"; i.serial = "ABC123";
        i.room = "Laundry"; i.category = "Appliance";
        i.purchaseDate = NOW - 365 * DAY; i.price = 700; i.warrantyMonths = 24;
        i.photoPath = "/private/washer.jpg";
        return i;
    }

    public static void main(String[] args) {
        Item full = full();
        check("full record 100%", InventoryInsights.completenessPercent(full) == 100);
        check("full not incomplete", !InventoryInsights.isIncomplete(full));
        check("no missing fields", InventoryInsights.missingFields(full).isEmpty());

        Item bare = new Item();
        check("bare record 0%", InventoryInsights.completenessPercent(bare) == 0);
        check("bare incomplete", InventoryInsights.isIncomplete(bare));
        check("health of empty = 0", InventoryInsights.healthPercent(Collections.emptyList()) == 0);
        check("health averages", InventoryInsights.healthPercent(Arrays.asList(full, bare)) == 50);
        check("incomplete count", InventoryInsights.incompleteCount(Arrays.asList(full, bare)) == 1);

        // Warranty status: bought 1y ago, 24m warranty -> covered, ~365d left
        check("warranty covered", InventoryInsights.warrantyStatus(full, NOW)
                == InventoryInsights.Warranty.COVERED);
        check("days left ~365", Math.abs(InventoryInsights.warrantyDaysLeft(full, NOW) - 365) <= 2);
        Item expiring = full(); expiring.purchaseDate = NOW - 700 * DAY;
        check("warranty ending soon", InventoryInsights.warrantyStatus(expiring, NOW)
                == InventoryInsights.Warranty.ENDING_SOON);
        Item expired = full(); expired.purchaseDate = NOW - 800 * DAY;
        check("warranty expired", InventoryInsights.warrantyStatus(expired, NOW)
                == InventoryInsights.Warranty.EXPIRED);
        check("warranty unknown", InventoryInsights.warrantyStatus(bare, NOW)
                == InventoryInsights.Warranty.UNKNOWN);

        // Maintenance overdue
        Item maint = full(); maint.maintenanceMonths = 6; maint.lastMaintenance = NOW - 200 * DAY;
        check("maintenance overdue", InventoryInsights.maintenanceOverdue(maint, NOW));
        maint.lastMaintenance = NOW - 10 * DAY;
        check("maintenance not overdue", !InventoryInsights.maintenanceOverdue(maint, NOW));

        // Value grouping
        Item tv = full(); tv.name = "TV"; tv.room = "Living"; tv.resaleValue = 900;
        Item noRoom = full(); noRoom.name = "Box"; noRoom.room = ""; noRoom.resaleValue = 10;
        List<Item> items = Arrays.asList(full, tv, noRoom);
        Map<String, Double> byRoom = InventoryInsights.valueByRoom(items, NOW);
        check("top room is Living", InventoryInsights.topRoom(items, NOW).equals("Living"));
        check("blank room grouped", byRoom.containsKey("No room"));
        check("category grouping", InventoryInsights.valueByCategory(items, NOW)
                .containsKey("Appliance"));

        // Duplicates: same serial, and same brand+model+room without serial
        Item dupSerial = full(); dupSerial.name = "Washer copy";
        Item a = full(); a.serial = ""; a.name = "Fridge"; a.model = "RF1"; a.room = "Kitchen";
        Item b = full(); b.serial = ""; b.name = "Fridge 2"; b.model = "rf1"; b.room = "kitchen";
        Item other = full(); other.serial = "ZZZ999"; other.model = "OTHER"; other.room = "Garage";
        List<List<Item>> groups = InventoryInsights.duplicates(
                Arrays.asList(full, dupSerial, a, b, other));
        check("two duplicate groups", groups.size() == 2);

        // Search: multi-token AND, serial + notes searchable
        full.notes = "bought on sale";
        check("search token AND", InventoryInsights.matches(full, "samsung laundry"));
        check("search serial", InventoryInsights.matches(full, "abc123"));
        check("search notes", InventoryInsights.matches(full, "sale"));
        check("search rejects missing token", !InventoryInsights.matches(full, "samsung kitchen"));
        check("empty query matches", InventoryInsights.matches(full, "  "));

        // Sorting: soonest warranty first, unknown last; value desc
        List<Item> sorted = new java.util.ArrayList<>(Arrays.asList(bare, full, expiring));
        sorted.sort(InventoryInsights.byWarrantyEnd());
        check("warranty sort", sorted.get(0) == expiring && sorted.get(2) == bare);
        List<Item> byVal = new java.util.ArrayList<>(Arrays.asList(noRoom, tv));
        byVal.sort(InventoryInsights.byValueDesc(NOW));
        check("value sort", byVal.get(0) == tv);

        // Item helpers
        check("item warrantyDaysLeft", Math.abs(full.warrantyDaysLeft(NOW) - 365) <= 2);
        check("item expiringSoon false", !full.warrantyExpiringSoon(NOW));
        check("item expiringSoon true", expiring.warrantyExpiringSoon(NOW));
        check("item age ~1y", Math.abs(full.ageYears(NOW) - 1.0) < 0.05);

        // Export carries the new summary + columns
        String csv = Exporter.toCsv(items);
        check("csv new columns", csv.contains("Warranty status") && csv.contains("Completeness %"));
        String html = Exporter.toHtml(items, "");
        check("html room summary", html.contains("Value by room") && html.contains("Living"));
        check("html health line", html.contains("Record health"));

        System.out.println("\n" + passed + "/" + passed + " InventoryInsights tests passed");
    }
}
