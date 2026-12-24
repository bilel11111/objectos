package com.bilel.objectos;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    static final int BG = 0xFF0B1220, CARD = 0xFF131C2E, CARD2 = 0xFF1A2740;
    static final int TEAL = 0xFF2DD4BF, TEAL_D = 0xFF0F766E, AMBER = 0xFFF59E0B;
    static final int RED = 0xFFEF4444, TXT = 0xFFF1F5F9, DIM = 0xFF94A3B8;
    static final String[] CATEGORIES = {"Appliance", "Electronics", "Furniture", "Bike / Vehicle",
            "Tool", "Kitchen", "Computer", "Camera", "Clothing", "Other"};
    static final String[] CURRENCIES = {"€", "$", "£", "DT"};
    static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    static final int REQ_CAMERA = 11, REQ_GALLERY = 12, REQ_NOTIF = 13;

    Db db;
    List<Item> items = new ArrayList<>();
    String query = "";
    int filter = 0; // 0 all, 1 warranty soon, 2 maintenance due
    Item editing;
    boolean inEditor;
    File pendingPhoto;
    // editor field refs
    EditText fName, fBrand, fModel, fSerial, fRoom, fPrice, fWarranty, fMaint, fResale, fManual, fNotes;
    TextView fPurchase, fLastMaint, ocrStatus;
    Spinner fCategory, fCurrency;
    ImageView photoView;
    long editPurchase, editLastMaint;
    String editPhotoPath = "", editOcr = "";

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new Db(this);
        Reminders.scheduleDaily(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        showHome();
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }

    TextView tv(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    Button btn(String s, int bg, int fg) {
        Button b = new Button(this);
        b.setText(s); b.setTextColor(fg); b.setTextSize(15);
        b.setBackground(round(bg, 14));
        b.setAllCaps(false);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        return b;
    }

    LinearLayout col(int pad) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        return l;
    }

    LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    // ---------- HOME ----------
    void showHome() {
        inEditor = false; fName = null; photoView = null;
        items = db.all();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = col(18);
        scroll.addView(page);
        root.addView(scroll);

        page.addView(tv("ObjectOS", 30, TXT, true));
        page.addView(tv("Never lose track of what you own, what it is worth, or how to take care of it.", 14, DIM, false));
        ImageView hero = new ImageView(this);
        hero.setImageResource(R.drawable.hero);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.setContentDescription("Organized home shelf scanned by ObjectOS");
        page.addView(hero, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(170), 14));

        long now = System.currentTimeMillis();
        double value = 0; int expiring = 0, maint = 0;
        for (Item i : items) {
            value += i.currentValue(now);
            long w = i.warrantyEnd();
            if (w > 0 && w - now < 90L * 86400000 && w >= now) expiring++;
            long m = i.nextMaintenance();
            if (m > 0 && m <= now + 7L * 86400000) maint++;
        }
        String cur = items.isEmpty() ? "€" : items.get(0).currency;

        LinearLayout dash = col(16);
        dash.setBackground(round(CARD, 18));
        dash.addView(tv("HOME INVENTORY VALUE", 12, TEAL, true));
        dash.addView(tv(String.format(Locale.US, "%.0f %s", value, cur), 34, TXT, true));
        dash.addView(tv(items.size() + " items  ·  " + expiring + " warranties ending <90d  ·  "
                + maint + " maintenance due", 14, DIM, false));
        if (!items.isEmpty()) {
            int incomplete = InventoryInsights.incompleteCount(items);
            int dupes = InventoryInsights.duplicates(items).size();
            String insight = "Record health " + InventoryInsights.healthPercent(items) + "%"
                    + "  ·  top room: " + InventoryInsights.topRoom(items, now)
                    + (incomplete > 0 ? "  ·  " + incomplete + " incomplete" : "  ·  all records complete ✓")
                    + (dupes > 0 ? "  ·  ⚠ " + dupes + " possible duplicate" + (dupes == 1 ? "" : "s") : "");
            dash.addView(tv(insight, 13, incomplete > 0 || dupes > 0 ? AMBER : TEAL, false));
        }
        page.addView(dash, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));

        EditText search = new EditText(this);
        search.setHint("Search name, brand, serial, room… (multi-word works)");
        search.setHintTextColor(DIM); search.setTextColor(TXT);
        search.setBackground(round(CARD, 14));
        search.setPadding(dp(14), dp(12), dp(14), dp(12));
        search.setText(query);
        page.addView(search, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] chipNames = {"All", "Warranty", "Maintenance", "Incomplete"};
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        for (int c = 0; c < chipNames.length; c++) {
            final int idx = c;
            Button chip = btn(chipNames[c], filter == c ? TEAL_D : CARD, TXT);
            chip.setOnClickListener(v -> { filter = idx; showHome(); });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.rightMargin = dp(8);
            chips.addView(chip, cp);
        }
        page.addView(chips, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        page.addView(listBox, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));

        Runnable renderList = () -> renderList(listBox);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString().toLowerCase(Locale.ROOT);
                renderList.run();
            }
            public void afterTextChanged(Editable s) {}
        });
        renderList.run();

        if (items.isEmpty()) {
            Button sample = btn("Load a sample home (demo data)", CARD2, TEAL);
            sample.setOnClickListener(v -> { seedSamples(); showHome(); });
            page.addView(sample, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(14), dp(10), dp(14), dp(18));
        actions.setBackgroundColor(BG);
        Button scan = btn("📷  Scan item", TEAL, 0xFF06231F);
        scan.setOnClickListener(v -> startCapture(true));
        Button add = btn("+ Add", CARD2, TXT);
        add.setOnClickListener(v -> openEditor(new Item(), true));
        Button exp = btn("Export", CARD2, TXT);
        exp.setOnClickListener(v -> exportDialog());
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        ap.rightMargin = dp(8);
        actions.addView(scan, ap);
        LinearLayout.LayoutParams ap2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ap2.rightMargin = dp(8);
        actions.addView(add, ap2);
        actions.addView(exp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.gravity = Gravity.BOTTOM;
        root.addView(actions, flp);
        scroll.setPadding(0, 0, 0, dp(84));
        scroll.setClipToPadding(false);
        setContentView(root);
    }

    void renderList(LinearLayout listBox) {
        listBox.removeAllViews();
        long now = System.currentTimeMillis();
        int shown = 0;
        for (Item i : items) {
            long w = i.warrantyEnd(), m = i.nextMaintenance();
            if (filter == 1 && !(w > 0 && w - now < 90L * 86400000)) continue;
            if (filter == 2 && !(m > 0 && m <= now + 30L * 86400000)) continue;
            if (filter == 3 && !InventoryInsights.isIncomplete(i)) continue;
            if (!InventoryInsights.matches(i, query)) continue;
            shown++;
            listBox.addView(itemCard(i, now),
                    lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        }
        if (shown == 0) {
            if (items.isEmpty()) {
                ImageView art = new ImageView(this);
                art.setImageResource(R.drawable.warranty);
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setContentDescription("Warranty shield protecting your documents");
                listBox.addView(art, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(220), 14));
            }
            TextView empty = tv(items.isEmpty()
                    ? "No items yet. Scan your first object — a laptop, fridge, bike — and ObjectOS tracks its warranty, value and care."
                    : "Nothing matches.", 15, DIM, false);
            empty.setPadding(0, dp(18), 0, 0);
            listBox.addView(empty);
        }
    }

    View itemCard(Item i, long now) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackground(round(CARD, 16));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        ImageView thumb = new ImageView(this);
        thumb.setBackground(round(CARD2, 12));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bmp = loadThumb(i.photoPath, 160);
        if (bmp != null) thumb.setImageBitmap(bmp);
        card.addView(thumb, new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, 0, 0);
        info.addView(tv(i.displayName(), 17, TXT, true));
        String sub = (i.brand + " " + i.model).trim();
        if (!i.room.isEmpty()) sub += (sub.isEmpty() ? "" : "  ·  ") + i.room;
        if (!sub.isEmpty()) info.addView(tv(sub, 13, DIM, false));
        long w = i.warrantyEnd();
        String badge; int badgeColor;
        if (w > 0 && w < now) { badge = "Warranty expired " + DAY.format(new Date(w)); badgeColor = RED; }
        else if (w > 0 && w - now < 90L * 86400000) { badge = "⚠ Warranty ends " + DAY.format(new Date(w)) + " (" + i.warrantyDaysLeft(now) + "d left)"; badgeColor = AMBER; }
        else if (w > 0) { badge = "✓ Warranty until " + DAY.format(new Date(w)); badgeColor = TEAL; }
        else { badge = "No warranty recorded"; badgeColor = DIM; }
        info.addView(tv(badge, 13, badgeColor, false));
        int completeness = InventoryInsights.completenessPercent(i);
        if (completeness < 75) {
            info.addView(tv("✎ " + completeness + "% complete — missing "
                    + String.join(", ", InventoryInsights.missingFields(i)), 12, AMBER, false));
        }
        long m = i.nextMaintenance();
        if (m > 0 && m <= now + 30L * 86400000) {
            info.addView(tv("🔧 Maintenance " + (m <= now ? "due" : DAY.format(new Date(m))), 13, AMBER, false));
        }
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView val = tv(String.format(Locale.US, "%.0f %s", i.currentValue(now), i.currency), 16, TEAL, true);
        card.addView(val);
        card.setOnClickListener(v -> openEditor(i, false));
        return card;
    }

    Bitmap loadThumb(String path, int max) {
        if (path == null || path.isEmpty()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int scale = 1;
            while (o.outWidth / scale > max * 2) scale *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = scale;
            return BitmapFactory.decodeFile(path, o);
        } catch (Exception e) { return null; }
    }

    // ---------- EDITOR ----------
    EditText field(LinearLayout page, String label, String value, int inputType) {
        TextView l = tv(label, 13, DIM, true);
        page.addView(l, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        EditText e = new EditText(this);
        e.setText(value == null ? "" : value);
        e.setTextColor(TXT); e.setHintTextColor(DIM);
        e.setBackground(round(CARD, 12));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setInputType(inputType);
        page.addView(e, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
        return e;
    }

    Spinner spinner(LinearLayout page, String label, String[] options, String selected) {
        page.addView(tv(label, 13, DIM, true),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        Spinner s = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, options);
        s.setAdapter(ad);
        s.setBackground(round(CARD, 12));
        s.setPadding(dp(8), dp(6), dp(8), dp(6));
        for (int k = 0; k < options.length; k++) {
            if (options[k].equals(selected)) { s.setSelection(k); break; }
        }
        page.addView(s, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
        return s;
    }

    TextView dateField(LinearLayout page, String label, long value, boolean purchase) {
        page.addView(tv(label, 13, DIM, true),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        TextView t = tv(value > 0 ? DAY.format(new Date(value)) : "Tap to set date", 16, TXT, false);
        t.setBackground(round(CARD, 12));
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        t.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            long cur = purchase ? editPurchase : editLastMaint;
            if (cur > 0) c.setTimeInMillis(cur);
            new DatePickerDialog(this, (view, y, mo, d) -> {
                Calendar picked = Calendar.getInstance();
                picked.set(y, mo, d, 12, 0, 0);
                if (purchase) editPurchase = picked.getTimeInMillis();
                else editLastMaint = picked.getTimeInMillis();
                t.setText(DAY.format(picked.getTime()));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        page.addView(t, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
        return t;
    }

    void openEditor(Item item, boolean isNew) {
        inEditor = true;
        editing = item;
        editPurchase = item.purchaseDate;
        editLastMaint = item.lastMaintenance;
        editPhotoPath = item.photoPath == null ? "" : item.photoPath;
        editOcr = item.ocrText == null ? "" : item.ocrText;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = col(18);
        scroll.addView(page);
        page.addView(tv(isNew ? "Add item" : "Item details", 26, TXT, true));

        photoView = new ImageView(this);
        photoView.setBackground(round(CARD, 16));
        photoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bmp = loadThumb(editPhotoPath, 600);
        if (bmp != null) photoView.setImageBitmap(bmp);
        page.addView(photoView, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(200), 14));

        LinearLayout photoBtns = new LinearLayout(this);
        photoBtns.setOrientation(LinearLayout.HORIZONTAL);
        Button cam = btn("📷 Photo + OCR", TEAL, 0xFF06231F);
        cam.setOnClickListener(v -> startCapture(false));
        Button gal = btn("Gallery", CARD2, TXT);
        gal.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_GALLERY);
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pp.rightMargin = dp(8);
        photoBtns.addView(cam, pp);
        photoBtns.addView(gal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(photoBtns, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));

        ocrStatus = tv(editOcr.isEmpty() ? "Tip: photograph the rating label or receipt — OCR pre-fills brand, model, price and date."
                : "OCR text saved with this item.", 13, DIM, false);
        page.addView(ocrStatus, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));

        fName = field(page, "NAME", item.name, InputType.TYPE_CLASS_TEXT);
        fBrand = field(page, "BRAND", item.brand, InputType.TYPE_CLASS_TEXT);
        fModel = field(page, "MODEL", item.model, InputType.TYPE_CLASS_TEXT);
        fSerial = field(page, "SERIAL NUMBER", item.serial, InputType.TYPE_CLASS_TEXT);
        fCategory = spinner(page, "CATEGORY", CATEGORIES, item.category);
        fRoom = field(page, "ROOM / LOCATION", item.room, InputType.TYPE_CLASS_TEXT);
        fPurchase = dateField(page, "PURCHASE DATE", editPurchase, true);
        fPrice = field(page, "PRICE PAID", item.price > 0 ? trimNum(item.price) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        fCurrency = spinner(page, "CURRENCY", CURRENCIES, item.currency);
        fWarranty = field(page, "WARRANTY (MONTHS)", item.warrantyMonths > 0 ? String.valueOf(item.warrantyMonths) : "24",
                InputType.TYPE_CLASS_NUMBER);
        fMaint = field(page, "MAINTENANCE EVERY (MONTHS, 0 = NONE)",
                item.maintenanceMonths > 0 ? String.valueOf(item.maintenanceMonths) : "",
                InputType.TYPE_CLASS_NUMBER);
        fLastMaint = dateField(page, "LAST MAINTENANCE", editLastMaint, false);
        fResale = field(page, "ESTIMATED RESALE VALUE", item.resaleValue > 0 ? trimNum(item.resaleValue) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        fManual = field(page, "MANUAL LINK (URL)", item.manualUrl, InputType.TYPE_TEXT_VARIATION_URI);
        if (item.manualUrl != null && item.manualUrl.startsWith("http")) {
            Button openManual = btn("Open manual", CARD2, TEAL);
            openManual.setOnClickListener(v -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fManual.getText().toString().trim()))); }
                catch (Exception e) { toast("No app can open that link"); }
            });
            page.addView(openManual, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        }
        fNotes = field(page, "NOTES", item.notes, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        fNotes.setMinLines(2);

        Button save = btn("Save item", TEAL, 0xFF06231F);
        save.setOnClickListener(v -> saveEditor(isNew));
        page.addView(save, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 22));

        if (!isNew) {
            Button del = btn("Delete item", 0xFF3B1220, RED);
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Delete this item?")
                    .setMessage(item.displayName())
                    .setPositiveButton("Delete", (d, w) -> { db.delete(item.id); showHome(); })
                    .setNegativeButton("Cancel", null).show());
            page.addView(del, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        }
        Button back = btn("← Back", CARD, DIM);
        back.setOnClickListener(v -> showHome());
        page.addView(back, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        setContentView(scroll);
    }

    String trimNum(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    double parseNum(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim().replace(",", ".")); }
        catch (Exception ex) { return 0; }
    }

    int parseInt(EditText e) {
        try { return Integer.parseInt(e.getText().toString().trim()); }
        catch (Exception ex) { return 0; }
    }

    void saveEditor(boolean isNew) {
        Item i = editing;
        i.name = fName.getText().toString().trim();
        i.brand = fBrand.getText().toString().trim();
        i.model = fModel.getText().toString().trim();
        i.serial = fSerial.getText().toString().trim();
        i.category = String.valueOf(fCategory.getSelectedItem());
        i.room = fRoom.getText().toString().trim();
        i.purchaseDate = editPurchase;
        i.price = parseNum(fPrice);
        i.currency = String.valueOf(fCurrency.getSelectedItem());
        i.warrantyMonths = parseInt(fWarranty);
        i.maintenanceMonths = parseInt(fMaint);
        i.lastMaintenance = editLastMaint;
        i.resaleValue = parseNum(fResale);
        i.manualUrl = fManual.getText().toString().trim();
        i.notes = fNotes.getText().toString().trim();
        i.photoPath = editPhotoPath;
        i.ocrText = editOcr;
        if (i.displayName().equals("Untitled item") && i.photoPath.isEmpty()) {
            toast("Give the item a name or a photo first");
            return;
        }
        if (isNew || i.id == 0) db.insert(i); else db.update(i);
        Reminders.scheduleDaily(this);
        toast("Saved ✓");
        showHome();
    }

    // ---------- CAMERA / GALLERY / OCR ----------
    void startCapture(boolean newItem) {
        if (newItem) { editing = new Item(); }
        try {
            File dir = new File(getCacheDir(), "camera");
            dir.mkdirs();
            pendingPhoto = new File(dir, "capture_" + System.currentTimeMillis() + ".jpg");
            Uri uri = FileProvider.getUriForFile(this, "com.bilel.objectos.fileprovider", pendingPhoto);
            Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cam.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(cam, REQ_CAMERA);
        } catch (Exception e) {
            toast("Camera unavailable: " + e.getMessage());
        }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK) return;
        try {
            File stored = null;
            if (req == REQ_CAMERA && pendingPhoto != null && pendingPhoto.exists()) {
                stored = storePhoto(pendingPhoto);
            } else if (req == REQ_GALLERY && data != null && data.getData() != null) {
                File tmp = new File(getCacheDir(), "picked.jpg");
                try (InputStream in = getContentResolver().openInputStream(data.getData());
                     OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[8192]; int n;
                    while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                stored = storePhoto(tmp);
            }
            if (stored == null) return;
            if (!inEditor) {
                openEditor(editing == null ? new Item() : editing, editing == null || editing.id == 0);
            }
            editPhotoPath = stored.getAbsolutePath();
            Bitmap bmp = loadThumb(editPhotoPath, 600);
            if (bmp != null && photoView != null) photoView.setImageBitmap(bmp);
            runOcr(stored);
        } catch (Exception e) {
            toast("Could not read photo: " + e.getMessage());
        }
    }

    File storePhoto(File src) throws Exception {
        File dir = new File(getFilesDir(), "photos");
        dir.mkdirs();
        File dst = new File(dir, "item_" + System.currentTimeMillis() + ".jpg");
        Bitmap bmp = loadThumb(src.getAbsolutePath(), 1400);
        if (bmp != null) {
            try (OutputStream out = new FileOutputStream(dst)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out);
            }
            return dst;
        }
        try (InputStream in = new java.io.FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        return dst;
    }

    void runOcr(File photo) {
        if (ocrStatus != null) ocrStatus.setText("Reading text on-device…");
        try {
            Bitmap bmp = BitmapFactory.decodeFile(photo.getAbsolutePath());
            if (bmp == null) { if (ocrStatus != null) ocrStatus.setText("Photo saved."); return; }
            InputImage image = InputImage.fromBitmap(bmp, 0);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(image)
                    .addOnSuccessListener(text -> {
                        String raw = text.getText();
                        editOcr = raw;
                        OcrParser.Result r = OcrParser.parse(raw);
                        int filled = 0;
                        if (fBrand != null && fBrand.getText().toString().isEmpty() && !r.brand.isEmpty()) { fBrand.setText(r.brand); filled++; }
                        if (fModel != null && fModel.getText().toString().isEmpty() && !r.model.isEmpty()) { fModel.setText(r.model); filled++; }
                        if (fSerial != null && fSerial.getText().toString().isEmpty() && !r.serial.isEmpty()) { fSerial.setText(r.serial); filled++; }
                        if (fPrice != null && fPrice.getText().toString().isEmpty() && r.price > 0) { fPrice.setText(trimNum(r.price)); filled++; }
                        if (r.purchaseDate > 0 && editPurchase == 0) {
                            editPurchase = r.purchaseDate;
                            if (fPurchase != null) fPurchase.setText(DAY.format(new Date(editPurchase)));
                            filled++;
                        }
                        if (fName != null && fName.getText().toString().isEmpty()
                                && (!r.brand.isEmpty() || !r.model.isEmpty())) {
                            fName.setText((r.brand + " " + r.model).trim());
                        }
                        if (ocrStatus != null) {
                            ocrStatus.setText(raw.trim().isEmpty()
                                    ? "No text found in photo — fill the fields manually."
                                    : "OCR pre-filled " + filled + " field(s). Check them before saving.");
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (ocrStatus != null) ocrStatus.setText("OCR failed (" + e.getMessage() + ") — manual entry still works.");
                    });
        } catch (Exception e) {
            if (ocrStatus != null) ocrStatus.setText("Photo saved. OCR unavailable.");
        }
    }

    // ---------- EXPORT ----------
    void exportDialog() {
        if (items.isEmpty()) { toast("Add items first"); return; }
        new AlertDialog.Builder(this)
                .setTitle("Export inventory")
                .setItems(new String[]{"Insurance report (HTML)", "Spreadsheet (CSV)"}, (d, which) -> {
                    try {
                        boolean html = which == 0;
                        String content = html ? Exporter.toHtml(items, "")
                                : Exporter.toCsv(items);
                        File dir = new File(getCacheDir(), "exports");
                        dir.mkdirs();
                        File f = new File(dir, html ? "objectos-inventory.html" : "objectos-inventory.csv");
                        try (OutputStream out = new FileOutputStream(f)) {
                            out.write(content.getBytes(StandardCharsets.UTF_8));
                        }
                        Uri uri = FileProvider.getUriForFile(this, "com.bilel.objectos.fileprovider", f);
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType(html ? "text/html" : "text/csv");
                        share.putExtra(Intent.EXTRA_STREAM, uri);
                        share.putExtra(Intent.EXTRA_SUBJECT, "ObjectOS home inventory");
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(share, "Share inventory report"));
                    } catch (Exception e) {
                        toast("Export failed: " + e.getMessage());
                    }
                }).show();
    }

    void seedSamples() {
        long now = System.currentTimeMillis();
        long month = 30L * 86400000;
        Object[][] rows = {
                {"Washing machine", "Samsung", "WW90TA046AX", "Appliance", "Laundry", 14, 649.0, 24, 6, 280.0},
                {"Laptop", "Lenovo", "IdeaPad 5 Pro", "Computer", "Office", 8, 899.0, 24, 0, 0.0},
                {"Refrigerator", "Bosch", "KGN39VLCT", "Appliance", "Kitchen", 30, 799.0, 24, 12, 0.0},
                {"Bicycle", "Trek", "FX 3 Disc", "Bike / Vehicle", "Garage", 20, 749.0, 60, 6, 380.0},
                {"TV", "LG", "OLED55C3", "Electronics", "Living room", 5, 1099.0, 24, 0, 0.0},
        };
        for (Object[] r : rows) {
            Item i = new Item();
            i.name = (String) r[0]; i.brand = (String) r[1]; i.model = (String) r[2];
            i.category = (String) r[3]; i.room = (String) r[4];
            i.purchaseDate = now - (Integer) r[5] * month;
            i.price = (Double) r[6]; i.warrantyMonths = (Integer) r[7];
            i.maintenanceMonths = (Integer) r[8]; i.resaleValue = (Double) r[9];
            i.lastMaintenance = now - 5 * month;
            i.notes = "Sample item — delete me.";
            db.insert(i);
        }
        toast("Sample home loaded");
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override public void onBackPressed() {
        if (inEditor) { showHome(); }
        else super.onBackPressed();
    }
}
