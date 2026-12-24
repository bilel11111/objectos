package com.bilel.objectos;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Insurance / moving inventory reports: CSV for spreadsheets, HTML for humans/PDF print. */
public final class Exporter {
    private Exporter() {}

    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private static String day(long t) { return t > 0 ? DAY.format(new Date(t)) : ""; }

    private static String csvCell(String s) {
        if (s == null) s = "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public static String toCsv(List<Item> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("Name,Brand,Model,Serial,Category,Room,Purchase date,Price,Currency,")
          .append("Warranty ends,Maintenance next,Estimated value,Manual,Notes,Warranty status,Completeness %\n");
        long now = System.currentTimeMillis();
        for (Item i : items) {
            sb.append(csvCell(i.displayName())).append(',')
              .append(csvCell(i.brand)).append(',')
              .append(csvCell(i.model)).append(',')
              .append(csvCell(i.serial)).append(',')
              .append(csvCell(i.category)).append(',')
              .append(csvCell(i.room)).append(',')
              .append(day(i.purchaseDate)).append(',')
              .append(String.format(Locale.US, "%.2f", i.price)).append(',')
              .append(csvCell(i.currency)).append(',')
              .append(day(i.warrantyEnd())).append(',')
              .append(day(i.nextMaintenance())).append(',')
              .append(String.format(Locale.US, "%.2f", i.currentValue(now))).append(',')
              .append(csvCell(i.manualUrl)).append(',')
              .append(csvCell(i.notes)).append(',')
              .append(InventoryInsights.warrantyStatus(i, now).name()).append(',')
              .append(InventoryInsights.completenessPercent(i)).append('\n');
        }
        return sb.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public static String toHtml(List<Item> items, String ownerLine) {
        long now = System.currentTimeMillis();
        double totalPaid = 0, totalValue = 0;
        for (Item i : items) { totalPaid += i.price; totalValue += i.currentValue(now); }
        String cur = items.isEmpty() ? "€" : items.get(0).currency;

        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html><head><meta charset='utf-8'>")
          .append("<title>ObjectOS — Home Inventory Report</title>")
          .append("<style>body{font-family:sans-serif;margin:32px;color:#0f172a}")
          .append("table{border-collapse:collapse;width:100%}th,td{border:1px solid #cbd5e1;padding:8px;text-align:left;font-size:14px}")
          .append("th{background:#0b1220;color:#fff}h1{margin-bottom:4px}.muted{color:#64748b}</style></head><body>");
        sb.append("<h1>Home Inventory Report</h1>");
        sb.append("<p class='muted'>Generated ").append(day(now)).append(" with ObjectOS");
        if (ownerLine != null && !ownerLine.isEmpty()) sb.append(" · ").append(esc(ownerLine));
        sb.append("</p>");
        sb.append(String.format(Locale.US,
                "<p><b>%d items</b> · Total paid: <b>%.0f %s</b> · Estimated current value: <b>%.0f %s</b></p>",
                items.size(), totalPaid, cur, totalValue, cur));
        sb.append("<table><tr><th>Item</th><th>Brand / Model</th><th>Serial</th><th>Room</th>")
          .append("<th>Purchased</th><th>Price</th><th>Warranty ends</th><th>Est. value</th></tr>");
        for (Item i : items) {
            sb.append("<tr><td>").append(esc(i.displayName())).append("</td><td>")
              .append(esc((i.brand + " " + i.model).trim())).append("</td><td>")
              .append(esc(i.serial)).append("</td><td>").append(esc(i.room)).append("</td><td>")
              .append(day(i.purchaseDate)).append("</td><td>")
              .append(String.format(Locale.US, "%.0f %s", i.price, i.currency)).append("</td><td>")
              .append(day(i.warrantyEnd())).append("</td><td>")
              .append(String.format(Locale.US, "%.0f %s", i.currentValue(now), i.currency))
              .append("</td></tr>");
        }
        sb.append("</table>");
        java.util.Map<String, Double> byRoom = InventoryInsights.valueByRoom(items, now);
        if (!byRoom.isEmpty()) {
            sb.append("<h2>Value by room</h2><ul>");
            for (java.util.Map.Entry<String, Double> e : byRoom.entrySet()) {
                sb.append("<li>").append(esc(e.getKey())).append(": <b>")
                  .append(String.format(Locale.US, "%.0f %s", e.getValue(), cur))
                  .append("</b></li>");
            }
            sb.append("</ul>");
        }
        sb.append(String.format(Locale.US,
                "<p class='muted'>Record health: %d%% complete · %d record(s) missing insurance details (serial/photo/price…).</p>",
                InventoryInsights.healthPercent(items), InventoryInsights.incompleteCount(items)));
        sb.append("<p class='muted'>Estimated values are the owner's estimates / depreciation, not appraisals.</p>");
        sb.append("</body></html>");
        return sb.toString();
    }
}
