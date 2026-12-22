package com.bilel.objectos;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java heuristics that turn raw OCR text (receipt / rating label / box)
 * into pre-filled inventory fields. No Android dependencies, so it is unit-testable.
 * Everything it extracts is a suggestion the user confirms in the editor.
 */
public final class OcrParser {

    public static class Result {
        public String brand = "";
        public String model = "";
        public String serial = "";
        public double price;
        public String currency = "";
        public long purchaseDate;
    }

    private static final Set<String> BRANDS = new HashSet<>(Arrays.asList(
            "samsung", "lg", "sony", "apple", "bosch", "siemens", "philips", "dyson",
            "miele", "whirlpool", "electrolux", "aeg", "beko", "hisense", "tcl",
            "xiaomi", "huawei", "honor", "oppo", "oneplus", "google", "microsoft",
            "hp", "dell", "lenovo", "asus", "acer", "msi", "canon", "nikon",
            "gopro", "dji", "bose", "jbl", "sonos", "ikea", "tefal", "rowenta",
            "krups", "delonghi", "nespresso", "kitchenaid", "smeg", "candy",
            "indesit", "hotpoint", "zanussi", "grundig", "sharp", "panasonic",
            "toshiba", "hitachi", "daikin", "mitsubishi", "carrier", "ariston"));

    private static final Pattern PRICE = Pattern.compile(
            "(?i)(?:total|amount|price|prix|montant|ttc)?[^0-9€$£]{0,12}(€|\\$|£)?\\s*([0-9]{1,3}(?:[ .,][0-9]{3})*(?:[.,][0-9]{2})|[0-9]+[.,][0-9]{2})\\s*(€|eur|\\$|usd|£|gbp|dt|tnd)?");
    private static final Pattern MODEL = Pattern.compile(
            "(?i)(?:model|modèle|type|ref|réf)[:\\s]*([A-Z0-9][A-Z0-9\\-/]{3,})");
    private static final Pattern SERIAL = Pattern.compile(
            "(?i)(?:s/n|serial|sn|n° de série|serie)[:\\s]*([A-Z0-9\\-]{5,})");
    private static final Pattern MODEL_TOKEN = Pattern.compile(
            "\\b(?=[A-Z0-9\\-]*[0-9])(?=[A-Z0-9\\-]*[A-Z])[A-Z][A-Z0-9]{2,}(?:-[A-Z0-9]+)*\\b");

    private OcrParser() {}

    public static Result parse(String text) {
        Result r = new Result();
        if (text == null || text.trim().isEmpty()) return r;
        String upper = text.toUpperCase(Locale.ROOT);

        // Brand: first known brand mentioned
        for (String line : text.split("\\n")) {
            for (String w : line.toLowerCase(Locale.ROOT).split("[^a-z]+")) {
                if (BRANDS.contains(w)) {
                    r.brand = capitalize(w);
                    break;
                }
            }
            if (!r.brand.isEmpty()) break;
        }

        Matcher mm = MODEL.matcher(text);
        if (mm.find()) r.model = mm.group(1).trim();
        if (r.model.isEmpty()) {
            Matcher tm = MODEL_TOKEN.matcher(upper);
            while (tm.find()) {
                String tok = tm.group();
                if (!tok.equalsIgnoreCase(r.brand) && tok.length() >= 5) { r.model = tok; break; }
            }
        }

        Matcher sm = SERIAL.matcher(text);
        if (sm.find()) r.serial = sm.group(1).trim();

        // Price: prefer the largest plausible amount on a total-ish line, else largest overall
        double best = 0; String bestCur = "";
        for (String line : text.split("\\n")) {
            Matcher pm = PRICE.matcher(line);
            while (pm.find()) {
                double v = parseAmount(pm.group(2));
                if (v > best && v < 1_000_000) {
                    best = v;
                    String cur = pm.group(3) != null ? pm.group(3) : pm.group(1);
                    if (cur != null) bestCur = normalizeCurrency(cur);
                }
            }
        }
        r.price = best;
        r.currency = bestCur;

        r.purchaseDate = parseDate(text);
        return r;
    }

    static double parseAmount(String s) {
        if (s == null) return 0;
        s = s.trim().replace(" ", "");
        // 1.299,00 (eu) vs 1,299.00 (us) vs 299,00 vs 299.00
        if (s.matches(".*\\.\\d{3},\\d{2}")) s = s.replace(".", "").replace(",", ".");
        else if (s.matches(".*,\\d{3}\\.\\d{2}")) s = s.replace(",", "");
        else if (s.matches(".*\\d,\\d{2}")) s = s.replace(".", "").replace(",", ".");
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
    }

    static String normalizeCurrency(String c) {
        switch (c.toLowerCase(Locale.ROOT)) {
            case "eur": return "€";
            case "usd": return "$";
            case "gbp": return "£";
            case "dt": case "tnd": return "DT";
            default: return c;
        }
    }

    static long parseDate(String text) {
        String[] patterns = {"dd/MM/yyyy", "dd-MM-yyyy", "dd.MM.yyyy", "yyyy-MM-dd",
                "MM/dd/yyyy", "dd/MM/yy", "d MMM yyyy", "MMM d, yyyy"};
        Matcher m = Pattern.compile("\\b(\\d{1,2}[/\\-. ]\\d{1,2}[/\\-. ]\\d{2,4}|\\d{4}-\\d{2}-\\d{2})\\b").matcher(text);
        while (m.find()) {
            String cand = m.group(1).trim();
            for (String p : patterns) {
                try {
                    SimpleDateFormat f = new SimpleDateFormat(p, Locale.ENGLISH);
                    f.setLenient(false);
                    long t = f.parse(cand).getTime();
                    long now = System.currentTimeMillis();
                    if (t > 946684800000L && t < now + 86400000L) return t; // 2000..tomorrow
                } catch (ParseException ignored) { }
            }
        }
        return 0;
    }

    private static String capitalize(String w) {
        if (w.equals("lg") || w.equals("hp") || w.equals("tcl") || w.equals("msi")
                || w.equals("aeg") || w.equals("dji") || w.equals("jbl")) {
            return w.toUpperCase(Locale.ROOT);
        }
        return Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }
}
