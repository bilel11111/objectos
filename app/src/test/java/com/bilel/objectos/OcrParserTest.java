package com.bilel.objectos;

/** Plain-JVM tests (no JUnit dependency): run via ./run-tests.sh */
public class OcrParserTest {
    static int passed = 0;

    static void check(String name, boolean cond) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
        System.out.println("ok - " + name);
    }

    public static void main(String[] args) {
        // Receipt (EU format)
        OcrParser.Result r = OcrParser.parse(
                "SAMSUNG\nWashing Machine WW90TA046AX\nDate: 12/03/2025\nTOTAL TTC 649,00 €\nS/N: ABC1234567");
        check("brand samsung", r.brand.equals("Samsung"));
        check("model token", r.model.contains("WW90TA046AX"));
        check("serial", r.serial.equals("ABC1234567"));
        check("price eu", Math.abs(r.price - 649.0) < 0.01);
        check("currency euro", r.currency.equals("€"));
        check("date parsed", r.purchaseDate > 0);

        // Rating label
        OcrParser.Result r2 = OcrParser.parse("BOSCH\nModel: KGN39VLCT\n220-240V 50Hz\nSerial No: 987654321");
        check("brand bosch", r2.brand.equals("Bosch"));
        check("model labelled", r2.model.equals("KGN39VLCT"));

        // US price
        OcrParser.Result r3 = OcrParser.parse("LG OLED TV\nTotal $1,299.00\n03/15/2025");
        check("brand LG caps", r3.brand.equals("LG"));
        check("price us", Math.abs(r3.price - 1299.0) < 0.01);
        check("currency dollar", r3.currency.equals("$"));

        // Empty / noise
        OcrParser.Result r4 = OcrParser.parse("");
        check("empty safe", r4.brand.isEmpty() && r4.price == 0);
        OcrParser.Result r5 = OcrParser.parse("hello world no data here");
        check("noise safe", r5.price == 0);

        // Warranty math
        Item i = new Item();
        i.purchaseDate = 1735689600000L; // 2025-01-01
        i.warrantyMonths = 24;
        check("warranty end +24m", i.warrantyEnd() > 1798000000000L && i.warrantyEnd() < 1799000000000L);
        i.price = 700; i.resaleValue = 0;
        double v = i.currentValue(i.purchaseDate + 365L * 86400000);
        check("depreciation ~6/7 after 1y", v > 580 && v < 620);
        i.resaleValue = 300;
        check("resale wins", i.currentValue(System.currentTimeMillis()) == 300);

        // Export
        java.util.List<Item> items = java.util.Arrays.asList(i);
        i.name = "Washer, front-load";
        String csv = Exporter.toCsv(items);
        check("csv header+quoted", csv.startsWith("Name,Brand") && csv.contains("\"Washer, front-load\""));
        String html = Exporter.toHtml(items, "");
        check("html report", html.contains("Home Inventory Report") && html.contains("Washer"));

        System.out.println("\n" + passed + "/" + passed + " tests passed");
    }
}
