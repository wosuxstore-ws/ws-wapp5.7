package com.wl.orders;

import android.content.Context;
import android.net.Uri;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

/** Photos of stock pieces (wbproducts_images), kept on the server in uploads/wb_products. */
final class StockPhotos {
    /** Full addresses of the "images" in a server reply. */
    static List<String> from(JSONObject response) {
        List<String> urls = new ArrayList<>();
        JSONArray images = response.optJSONArray("images");
        for (int i = 0; images != null && i < images.length(); i++) {
            String url = url(images.optString(i));
            if (!url.isEmpty()) urls.add(url);
        }
        return urls;
    }

    /** Why there is no photo, to show in place of an empty box. */
    static String note(JSONObject response) {
        if (!response.has("images")) return "No photo: upload the new PHP files to public_html/api";
        return response.optString("photo_note");
    }

    /** Shown when the database names a picture but the phone cannot open it. */
    static String failed(String url) {
        return "Couldn't open photo:\n" + url;
    }

    private static String url(String value) {
        String f = value == null ? "" : value.trim();
        if (f.isEmpty() || f.startsWith("http://") || f.startsWith("https://")) return f;
        int folder = f.lastIndexOf("wb_products/");
        f = folder >= 0 ? f.substring(folder + "wb_products/".length()) : f.substring(f.lastIndexOf('/') + 1);
        return ApiConfig.WB_IMAGE_BASE_URL + "wb_products/" + Uri.encode(f, "/");
    }
}
