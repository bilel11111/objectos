package com.bilel.objectos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java inventory analytics (no Android deps, unit-tested): record
 * completeness, warranty health, value by room/category, duplicate
 * detection and multi-token search. Used by the dashboard, item cards,
 * the "Incomplete" filter and the HTML export summary.
 */
public final class InventoryInsights {
    private InventoryInsights() {}

    public static final long DAY_MS = 86400000L;

    /** Fields that make a record insurance-ready, in display order. */
    public static List<String> missingFields(Item i) {
        List<String> missing = new ArrayList<>();
        if (blank(i.name) && blank(i.brand)) missing.add("name/brand");
        if (blank(i.model)) missing.add("model");
        if (blank(i.serial)) missing.add("serial");
        if (blank(i.room)) missing.add("room");
        if (i.purchaseDate <= 0) missing.add("purchase date");
        if (i.price <= 0) missing.add("price");
        if (i.warrantyMonths <= 0) missing.add("warranty");
        if (blank(i.photoPath)) missing.add("photo");
        return missing;
    }

    /** 0..100 — share of insurance-ready fields present. */
    public static int completenessPercent(Item i) {
        return (8 - missingFields(i).size()) * 100 / 8;
    }

    public static boolean isIncomplete(Item i) {
        return completenessPercent(i) < 75;
    }

    /** Average completeness across the inventory, 0 when empty. */
    public static int healthPercent(List<Item> items) {
        if (items == null || items.isEmpty()) return 0;
        long sum = 0;
        for (Item i : items) sum += completenessPercent(i);
        return (int) Math.round(sum / (double) items.size());
    }

    public static int incompleteCount(List<Item> items) {
        int n = 0;
        if (items != null) for (Item i : items) if (isIncomplete(i)) n++;
        return n;
    }

    /** Days until warranty ends; negative = already expired, Long.MIN_VALUE = unknown. */
    public static long warrantyDaysLeft(Item i, long now) {
        long end = i.warrantyEnd();
        if (end <= 0) return Long.MIN_VALUE;
        return Math.floorDiv(end - now, DAY_MS);
    }

    public enum Warranty { UNKNOWN, EXPIRED, ENDING_SOON, COVERED }

    public static Warranty warrantyStatus(Item i, long now) {
        long days = warrantyDaysLeft(i, now);
        if (days == Long.MIN_VALUE) return Warranty.UNKNOWN;
        if (days < 0) return Warranty.EXPIRED;
        if (days <= 90) return Warranty.ENDING_SOON;
        return Warranty.COVERED;
    }

    public static boolean maintenanceOverdue(Item i, long now) {
        long m = i.nextMaintenance();
        return m > 0 && m <= now;
    }

    /** Estimated current value grouped by room (blank room = "No room"), biggest first. */
    public static Map<String, Double> valueByRoom(List<Item> items, long now) {
        return grouped(items, now, true);
    }

    public static Map<String, Double> valueByCategory(List<Item> items, long now) {
        return grouped(items, now, false);
    }

    private static Map<String, Double> grouped(List<Item> items, long now, boolean byRoom) {
        Map<String, Double> sums = new LinkedHashMap<>();
        if (items != null) {
            for (Item i : items) {
                String key = byRoom
                        ? (blank(i.room) ? "No room" : i.room.trim())
                        : (blank(i.category) ? "Other" : i.category.trim());
                sums.merge(key, i.currentValue(now), Double::sum);
            }
        }
        List<Map.Entry<String, Double>> entries = new ArrayList<>(sums.entrySet());
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        Map<String, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : entries) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Name of the room holding the most estimated value, or "" when empty. */
    public static String topRoom(List<Item> items, long now) {
        Map<String, Double> byRoom = valueByRoom(items, now);
        return byRoom.isEmpty() ? "" : byRoom.keySet().iterator().next();
    }

    /**
     * Likely duplicates: same non-blank serial, or same brand+model+room.
     * Returns groups of 2+ items (each item appears in at most one group).
     */
    public static List<List<Item>> duplicates(List<Item> items) {
        List<List<Item>> groups = new ArrayList<>();
        if (items == null) return groups;
        boolean[] used = new boolean[items.size()];
        for (int a = 0; a < items.size(); a++) {
            if (used[a]) continue;
            List<Item> group = new ArrayList<>();
            group.add(items.get(a));
            for (int b = a + 1; b < items.size(); b++) {
                if (!used[b] && sameObject(items.get(a), items.get(b))) {
                    group.add(items.get(b));
                    used[b] = true;
                }
            }
            if (group.size() > 1) { groups.add(group); used[a] = true; }
        }
        return groups;
    }

    static boolean sameObject(Item a, Item b) {
        if (!blank(a.serial) && !blank(b.serial)) {
            return a.serial.trim().equalsIgnoreCase(b.serial.trim());
        }
        return !blank(a.brand) && !blank(a.model)
                && a.brand.trim().equalsIgnoreCase(b.brand.trim())
                && a.model.trim().equalsIgnoreCase(b.model.trim())
                && norm(a.room).equals(norm(b.room));
    }

    /**
     * Multi-token AND search over name/brand/model/serial/room/category/notes.
     * "samsung kitchen" matches a Samsung item in the kitchen; serials work too.
     */
    public static boolean matches(Item i, String query) {
        if (query == null || query.trim().isEmpty()) return true;
        String hay = (i.displayName() + " " + safe(i.brand) + " " + safe(i.model) + " "
                + safe(i.serial) + " " + safe(i.room) + " " + safe(i.category) + " "
                + safe(i.notes)).toLowerCase(Locale.ROOT);
        for (String token : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (!hay.contains(token)) return false;
        }
        return true;
    }

    /** Soonest warranty expiry first; items without warranty go last. */
    public static Comparator<Item> byWarrantyEnd() {
        return (a, b) -> {
            long ea = a.warrantyEnd(), eb = b.warrantyEnd();
            if (ea <= 0 && eb <= 0) return 0;
            if (ea <= 0) return 1;
            if (eb <= 0) return -1;
            return Long.compare(ea, eb);
        };
    }

    /** Most valuable first (estimated current value). */
    public static Comparator<Item> byValueDesc(long now) {
        return (a, b) -> Double.compare(b.currentValue(now), a.currentValue(now));
    }

    private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }
    private static String safe(String s) { return s == null ? "" : s; }
    private static String norm(String s) { return safe(s).trim().toLowerCase(Locale.ROOT); }
}
