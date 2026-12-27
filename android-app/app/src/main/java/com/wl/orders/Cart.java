package com.wl.orders;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Products waiting to be sold. Kept on the phone, so it survives closing the app. */
final class Cart {
    static JSONArray load(Context c) {
        try {
            return new JSONArray(c.getSharedPreferences("cart", 0).getString("items", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void save(Context c, JSONArray items) {
        c.getSharedPreferences("cart", 0).edit().putString("items", items.toString()).apply();
    }

    /** One line per cable roll. Scanning the same roll again changes nothing. */
    static void addCable(Context c, JSONObject product, String sku, JSONObject cable) {
        JSONArray items = load(c);
        try {
            for (int i = 0; i < items.length(); i++) {
                JSONObject l = items.getJSONObject(i);
                if (l.optBoolean("cable") && l.getJSONArray("skus").optString(0).equals(sku)) return;
            }
            String unit = cable.getString("unit");
            double price = product.optDouble("max_sale", 0);
            JSONObject line = new JSONObject().put("cable", true)
                    .put("product_id", product.optInt("id")).put("name", product.optString("name"))
                    .put("skus", new JSONArray().put(sku))
                    .put("unit", unit).put("qty", 1)
                    .put("stock_unit", unit).put("stock_length", cable.getDouble("length"))
                    .put("price", price > 0 ? CableUnits.text(price) : "")       // per 1 unit
                    .put("meter_price", price / CableUnits.meters(unit));
            String img = product.optString("photo");
            if (img.isEmpty()) img = QrExistsSheet.imageUrl(Format.str(product, "img"));
            if (!img.isEmpty()) line.put("img", img);
            items.put(line);
        } catch (JSONException ignored) {
            return;
        }
        save(c, items);
    }

    static void add(Context c, JSONObject product, String sku) {
        JSONArray items = load(c);
        try {
            JSONObject line = null;
            for (int i = 0; i < items.length(); i++) {
                JSONObject l = items.getJSONObject(i);
                if (!l.optBoolean("cable") && l.optInt("product_id") == product.optInt("id")) line = items.getJSONObject(i);
            }
            boolean isNew = line == null;
            if (isNew) {
                line = new JSONObject().put("product_id", product.optInt("id")).put("name", product.optString("name"))
                        .put("price", product.optString("max_sale")).put("qty", 0).put("skus", new JSONArray());
                items.put(line);
            }
            // photo for the sale page: the stock photo if the popup had one, else the product picture
            String img = product.optString("photo");
            if (img.isEmpty()) img = QrExistsSheet.imageUrl(Format.str(product, "img"));
            if (!img.isEmpty()) line.put("img", img);
            JSONArray skus = line.getJSONArray("skus");
            boolean seen = sku != null && skus.toString().contains("\"" + sku + "\"");
            if (sku != null && !seen) skus.put(sku);
            // scanning the same sticker again must not raise the quantity
            int qty = line.getInt("qty");
            line.put("qty", isNew ? 1 : sku == null ? qty + 1 : Math.max(qty, skus.length()));
        } catch (JSONException ignored) {
            return;
        }
        save(c, items);
    }
}
