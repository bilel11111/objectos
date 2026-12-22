package com.bilel.objectos;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Local-first storage. Inventory never leaves the phone unless the user exports it. */
public class Db extends SQLiteOpenHelper {
    private static final String NAME = "objectos.db";
    private static final int VERSION = 1;

    public Db(Context ctx) { super(ctx, NAME, null, VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT, brand TEXT, model TEXT, serial TEXT, category TEXT, room TEXT," +
                "purchase_date INTEGER, price REAL, currency TEXT, warranty_months INTEGER," +
                "maintenance_months INTEGER, last_maintenance INTEGER, resale_value REAL," +
                "manual_url TEXT, notes TEXT, photo_path TEXT, ocr_text TEXT, created_at INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldV, int newV) { }

    private ContentValues values(Item i) {
        ContentValues v = new ContentValues();
        v.put("name", i.name); v.put("brand", i.brand); v.put("model", i.model);
        v.put("serial", i.serial); v.put("category", i.category); v.put("room", i.room);
        v.put("purchase_date", i.purchaseDate); v.put("price", i.price);
        v.put("currency", i.currency); v.put("warranty_months", i.warrantyMonths);
        v.put("maintenance_months", i.maintenanceMonths);
        v.put("last_maintenance", i.lastMaintenance); v.put("resale_value", i.resaleValue);
        v.put("manual_url", i.manualUrl); v.put("notes", i.notes);
        v.put("photo_path", i.photoPath); v.put("ocr_text", i.ocrText);
        v.put("created_at", i.createdAt);
        return v;
    }

    public long insert(Item i) {
        i.createdAt = System.currentTimeMillis();
        i.id = getWritableDatabase().insert("items", null, values(i));
        return i.id;
    }

    public void update(Item i) {
        getWritableDatabase().update("items", values(i), "id=?",
                new String[]{String.valueOf(i.id)});
    }

    public void delete(long id) {
        getWritableDatabase().delete("items", "id=?", new String[]{String.valueOf(id)});
    }

    public List<Item> all() {
        List<Item> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("items", null, null, null, null, null,
                "created_at DESC")) {
            while (c.moveToNext()) {
                Item i = new Item();
                i.id = c.getLong(c.getColumnIndexOrThrow("id"));
                i.name = str(c, "name"); i.brand = str(c, "brand"); i.model = str(c, "model");
                i.serial = str(c, "serial"); i.category = str(c, "category");
                i.room = str(c, "room");
                i.purchaseDate = c.getLong(c.getColumnIndexOrThrow("purchase_date"));
                i.price = c.getDouble(c.getColumnIndexOrThrow("price"));
                i.currency = str(c, "currency");
                i.warrantyMonths = c.getInt(c.getColumnIndexOrThrow("warranty_months"));
                i.maintenanceMonths = c.getInt(c.getColumnIndexOrThrow("maintenance_months"));
                i.lastMaintenance = c.getLong(c.getColumnIndexOrThrow("last_maintenance"));
                i.resaleValue = c.getDouble(c.getColumnIndexOrThrow("resale_value"));
                i.manualUrl = str(c, "manual_url"); i.notes = str(c, "notes");
                i.photoPath = str(c, "photo_path"); i.ocrText = str(c, "ocr_text");
                i.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                out.add(i);
            }
        }
        return out;
    }

    private static String str(Cursor c, String col) {
        String s = c.getString(c.getColumnIndexOrThrow(col));
        return s == null ? "" : s;
    }
}
