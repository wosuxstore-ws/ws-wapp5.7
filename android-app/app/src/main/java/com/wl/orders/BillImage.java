package com.wl.orders;

import android.content.Context;
import android.graphics.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Draws the receipt for one sale as a picture. */
final class BillImage {
    private static final int BLUE = 0xFF0A66FF, BOX = 0xFFDFE9FF, GREY = 0xFF44506B;
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Your sample receipt is the template. All numbers below are positions on that picture:
     * the top part, then one row per product, then the totals and barcode.
     */
    static Bitmap draw(Context context, JSONArray items, String customer, int invoiceId) {
        return draw(context, items, customer, invoiceId, new Date(), -1);
    }

    /** date and paid come from a saved invoice; paid below 0 means "add up the lines". */
    static Bitmap draw(Context context, JSONArray items, String customer, int invoiceId, Date date, double paid) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        Bitmap t = BitmapFactory.decodeResource(context.getResources(), R.drawable.bill_template, options);
        int rows = Math.max(120, items.length() * 75 + 30);
        int extra = rows - 120;
        Bitmap image = Bitmap.createBitmap(1190, (1040 + extra) * 2, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(image);
        c.scale(2, 2);
        c.translate(-150, -20);
        p.setFilterBitmap(true);
        part(c, t, 20, 480, 20, 460);
        part(c, t, 424, 425, 480, rows);       // plain card background behind the rows
        part(c, t, 600, 1060, 600 + extra, 460);

        // border of the product box
        c.save();
        c.clipRect(150, 480, 745, 620 + extra);
        outline(c, 193.5f, 440, 704.5f, 599 + extra, 16, BOX);
        c.restore();

        String billNo = String.valueOf(1000000 + invoiceId);
        text(c, new SimpleDateFormat("dd MMM yyyy \u2022 hh:mm a", Locale.US).format(date),
                247, 407, 20, Color.BLACK, true, Paint.Align.LEFT);
        text(c, invoiceId > 0 ? "WS-" + billNo : "After confirm", 565, 408, 21, Color.BLACK, true, Paint.Align.LEFT);

        double total = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject line = items.optJSONObject(i);
            String name = line.optString("name");
            int most = line.has("unit") ? 21 : 24;
            if (name.length() > most) name = name.substring(0, most - 1) + "\u2026";
            double sum = line.has("amount") ? line.optDouble("amount")
                    : Math.round(line.optDouble("price", 0) * line.optDouble("qty") * 100) / 100.0;
            if (sum > 0) total += sum;
            float y = 532 + i * 75;
            text(c, name, 208, y, 21, Color.BLACK, true, Paint.Align.LEFT);
            boolean cable = line.has("unit");
            fill(c, cable ? 468 : 490, y - 23, cable ? 572 : 560, y + 8, 15.5f, 0xFFE5EBFC);
            String amount = cable ? CableUnits.text(line.optDouble("qty")) + " "
                    + CableUnits.shortName(line.optString("unit")) : "Qty: " + line.optInt("qty");
            text(c, amount, cable ? 520 : 525, y - 1, 18, GREY, false, Paint.Align.CENTER);
            text(c, sum < 0 ? "\u2014" : money(sum), 692, y, 22, Color.BLACK, true, Paint.Align.RIGHT);
        }

        if (paid >= 0) total = paid;
        text(c, money(total), 692, 645 + extra, 21, Color.BLACK, false, Paint.Align.RIGHT);
        text(c, "-" + money(0), 692, 675 + extra, 21, BLUE, false, Paint.Align.RIGHT);
        text(c, money(0), 692, 705 + extra, 21, Color.BLACK, false, Paint.Align.RIGHT);
        text(c, money(total), 689, 756 + extra, 30, Color.BLACK, true, Paint.Align.RIGHT);

        if (invoiceId > 0) {
            barcode(c, "WS" + billNo, 896 + extra);
            p.setLetterSpacing(0.45f);
            text(c, "WS" + billNo, 452, 1006 + extra, 21, Color.BLACK, false, Paint.Align.CENTER);
            p.setLetterSpacing(0f);
        }
        return image;
    }

    /** Copies a horizontal strip of the template (positions on the sample) onto the bill. */
    private static void part(Canvas c, Bitmap t, int fromY, int toY, int atY, int height) {
        c.drawBitmap(t, new Rect(0, (fromY - 20) * 2, t.getWidth(), Math.min(t.getHeight(), (toY - 20) * 2)),
                new RectF(150, atY, 745, atY + height), p);
    }

    private static void fill(Canvas c, float l, float t, float r, float b, float radius, int color) {
        p.setColor(color);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, p);
    }

    private static void outline(Canvas c, float l, float t, float r, float b, float radius, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        fill(c, l, t, r, b, radius, color);
        p.setStyle(Paint.Style.FILL);
    }

    private static String money(double v) {
        return String.format(Locale.US, "Rs. %.2f", v);
    }

    private static void text(Canvas c, String s, float x, float y, float size, int color,
                             boolean bold, Paint.Align align) {
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    /** Code 39, so a barcode scanner can read the bill number. w = wide, n = narrow. */
    private static void barcode(Canvas c, String value, float top) {
        String[] digits = {"nnnwwnwnn", "wnnwnnnnw", "nnwwnnnnw", "wnwwnnnnn", "nnnwwnnnw",
                "wnnwwnnnn", "nnwwwnnnn", "nnnwnnwnw", "wnnwnnwnn", "nnwwnnwnn"};
        String full = "*" + value + "*";
        float unit = 2.25f, x = 448 - full.length() * 16 * unit / 2;
        p.setColor(Color.BLACK);
        for (char ch : full.toCharArray()) {
            String code = ch == '*' ? "nwnnwnwnn" : ch == 'W' ? "wwwnnnnnn"
                    : ch == 'S' ? "nnwnnnwnn" : digits[ch - '0'];
            for (int i = 0; i < 9; i++) {
                float width = code.charAt(i) == 'w' ? 3 * unit : unit;
                if (i % 2 == 0) c.drawRect(x, top, x + width, top + 78, p);
                x += width;
            }
            x += unit;
        }
    }
}
