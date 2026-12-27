package com.wl.orders;

import android.graphics.Bitmap;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.VolleyError;
import com.android.volley.toolbox.ImageLoader;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Popup shown instead of the form when the scanned sticker id is already in wbstock_in_flow.
 * Shows the product the sticker belongs to (picture, name, category, min / max sale price) and a
 * "Similar product" list (same category in wbproducts). Tapping a similar product shows it above.
 * Buttons: scan again (QR), Sell, Add to cart. Top: back arrow (left) and cross (right).
 */
final class QrExistsSheet {

    interface Actions {
        /** Add to cart / Sell was tapped for the product that is currently shown. */
        void onAddToCart(JSONObject product);
        void onSell(JSONObject product);
        /** The popup is gone (any way). */
        void onClosed();
        /** The cross was tapped: also leave the scanner screen. */
        void onCloseScanner();
    }

    private final AppCompatActivity activity;
    private final BottomSheetDialog dialog;
    private final Actions actions;

    private final ImageView image;
    private final TextView tvName, tvCategory, tvMin, tvMax, tvChip, tvCount, tvNoSimilar;
    private final LinearLayout list;
    private View thumbScroll;
    private String photoNote;
    private TextView tvPhotoNote;
    private LinearLayout thumbs;
    private final String categoryName;
    private final List<String> photos = new ArrayList<>();   // full addresses, scanned piece only

    private final List<JSONObject> items = new ArrayList<>();   // [0] = the scanned product, then similar ones
    private final List<View> rows = new ArrayList<>();
    private int selected = 0;
    private boolean closeScannerToo = false;
    private int imageToken = 0;   // so a slow picture of an earlier choice can't replace a newer one

    private QrExistsSheet(AppCompatActivity activity, String sku, JSONObject response, Actions actions) {
        this.activity = activity;
        this.actions = actions;
        this.categoryName = response.optString("category_name", "");

        dialog = new BottomSheetDialog(activity, R.style.ThemeOverlay_WLOrders_BottomSheetDialog);
        View sheet = LayoutInflater.from(activity).inflate(R.layout.sheet_qr_exists, null);

        // tall sheet: the middle scrolls, the buttons stay at the bottom
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        sheet.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (dm.heightPixels * 0.9f)));

        image = sheet.findViewById(R.id.qrExImage);
        tvName = sheet.findViewById(R.id.qrExName);
        tvCategory = sheet.findViewById(R.id.qrExCategory);
        tvMin = sheet.findViewById(R.id.qrExMin);
        tvMax = sheet.findViewById(R.id.qrExMax);
        tvChip = sheet.findViewById(R.id.qrExChip);
        tvCount = sheet.findViewById(R.id.qrExSimilarCount);
        tvNoSimilar = sheet.findViewById(R.id.qrExNoSimilar);
        list = sheet.findViewById(R.id.qrExList);

        tvChip.setText(activity.getString(R.string.qr_exists_chip, sku));

        photos.addAll(StockPhotos.from(response));
        photoNote = StockPhotos.note(response);

        JSONObject product = response.optJSONObject("product");
        if (product != null) {
            if (!photos.isEmpty()) {
                try {
                    product.put("photo", photos.get(0));
                } catch (org.json.JSONException ignored) { }
            }
            if (response.optBoolean("is_cable")) {
                try {
                    product.put("is_cable", true);
                    JSONObject cable = response.optJSONObject("cable");
                    if (cable != null) {
                        product.put("cable", cable);
                        tvChip.setText(sku + " \u00B7 " + CableUnits.text(cable.optDouble("length")) + " "
                                + cable.optString("unit") + " left");
                    }
                } catch (org.json.JSONException ignored) { }
            }
            items.add(product);
        }
        JSONArray similar = response.optJSONArray("similar");
        if (similar != null) {
            for (int i = 0; i < similar.length(); i++) {
                JSONObject s = similar.optJSONObject(i);
                if (s != null) items.add(s);
            }
        }

        tvPhotoNote = sheet.findViewById(R.id.qrExPhotoNote);
        buildThumbs(sheet);
        buildList(similar == null ? 0 : similar.length());
        showProduct(0);

        // back arrow and QR icon: back to scanning. Cross: leave the scanner screen too.
        sheet.findViewById(R.id.qrExBack).setOnClickListener(v -> dialog.dismiss());
        sheet.findViewById(R.id.qrExScan).setOnClickListener(v -> dialog.dismiss());
        sheet.findViewById(R.id.qrExClose).setOnClickListener(v -> {
            closeScannerToo = true;
            dialog.dismiss();
        });
        sheet.findViewById(R.id.qrExCart).setOnClickListener(v -> {
            if (!items.isEmpty()) actions.onAddToCart(items.get(selected));
        });
        sheet.findViewById(R.id.qrExSell).setOnClickListener(v -> {
            if (!items.isEmpty()) actions.onSell(items.get(selected));
        });

        dialog.setContentView(sheet);
        dialog.setOnShowListener(d -> {
            View container = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (container != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(container);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        dialog.setOnDismissListener(d -> {
            actions.onClosed();
            if (closeScannerToo) actions.onCloseScanner();
        });
    }

    static BottomSheetDialog show(AppCompatActivity activity, String sku, JSONObject response, Actions actions) {
        QrExistsSheet s = new QrExistsSheet(activity, sku, response, actions);
        s.dialog.show();
        return s.dialog;
    }

    // ---- similar list ------------------------------------------------------

    private void buildList(int similarCount) {
        tvCount.setText(similarCount == 0 ? "" : activity.getString(R.string.qr_exists_similar_count, similarCount));
        if (items.size() <= 1) {
            tvNoSimilar.setVisibility(View.VISIBLE);
            if (items.isEmpty()) return;
        }
        LayoutInflater inflater = LayoutInflater.from(activity);
        for (int i = 0; i < items.size(); i++) {
            JSONObject p = items.get(i);
            View row = inflater.inflate(R.layout.item_qr_similar, list, false);
            ((TextView) row.findViewById(R.id.simName)).setText(Format.str(p, "name"));
            ((TextView) row.findViewById(R.id.simPrice)).setText(priceRange(p));
            loadImage((ImageView) row.findViewById(R.id.simImage), imageUrl(Format.str(p, "img")), 160, null);
            final int index = i;
            row.setOnClickListener(v -> showProduct(index));
            list.addView(row);
            rows.add(row);
        }
    }

    private void showProduct(int index) {
        if (items.isEmpty()) {
            tvName.setText(R.string.qr_exists_unknown);
            tvChip.setVisibility(View.GONE);
            return;
        }
        selected = index;
        JSONObject p = items.get(index);

        tvName.setText(Format.str(p, "name"));
        tvCategory.setText(categoryName);
        tvCategory.setVisibility(categoryName.isEmpty() ? View.GONE : View.VISIBLE);
        tvMin.setText(Format.money(Format.str(p, "min_sale")));
        tvMax.setText(activity.getString(R.string.qr_exists_max_chip, Format.money(Format.str(p, "max_sale"))));
        tvChip.setVisibility(index == 0 ? View.VISIBLE : View.GONE);   // "Added · WS04-1-3" belongs to the scanned product

        for (int i = 0; i < rows.size(); i++) rows.get(i).setSelected(i == index);

        // The scanned product shows its own stock photos (the product picture if it has none).
        boolean own = index == 0 && !photos.isEmpty();
        thumbScroll.setVisibility(own && photos.size() > 1 ? View.VISIBLE : View.GONE);
        String url = own ? photos.get(0) : imageUrl(Format.str(p, "img"));
        showPicture(url);
        if (url.isEmpty()) note(index == 0 ? photoNote : "No picture for this product");
        if (own) markThumb(0);
    }

    private void showPicture(String url) {
        image.setImageDrawable(null);
        note("");
        int token = ++imageToken;
        loadImage(image, url, 1080, () -> token == imageToken);
    }

    private void note(String text) {
        tvPhotoNote.setText(text);
        tvPhotoNote.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void buildThumbs(View sheet) {
        thumbScroll = sheet.findViewById(R.id.qrExThumbScroll);
        thumbs = sheet.findViewById(R.id.qrExThumbs);
        for (int i = 0; i < photos.size(); i++) {
            ImageView thumb = GalleryThumb.create(activity);
            loadImage(thumb, photos.get(i), 200, null);
            final int index = i;
            thumb.setOnClickListener(v -> {
                showPicture(photos.get(index));
                markThumb(index);
            });
            thumbs.addView(thumb);
        }
    }

    /** The photo being shown gets a blue border. */
    private void markThumb(int index) {
        for (int i = 0; i < thumbs.getChildCount(); i++) thumbs.getChildAt(i).setSelected(i == index);
    }

    private static String priceRange(JSONObject p) {
        return Format.money(Format.str(p, "min_sale")) + "  –  " + Format.money(Format.str(p, "max_sale"));
    }

    // ---- pictures ----------------------------------------------------------

    /** A full http(s) address is used as it is; a plain file name gets the product pictures folder in front. */
    static String imageUrl(String img) {
        String f = img == null ? "" : img.trim();
        if (f.isEmpty()) return "";
        if (f.startsWith("http://") || f.startsWith("https://")) return f;
        if (f.startsWith("wb_products/")) return ApiConfig.WB_IMAGE_BASE_URL + f;
        int slash = f.lastIndexOf('/');
        if (slash >= 0) f = f.substring(slash + 1);
        return ApiConfig.PRODUCT_IMAGE_BASE_URL + Uri.encode(f);
    }

    private interface StillWanted { boolean check(); }

    private void loadImage(ImageView view, String url, int size, StillWanted stillWanted) {
        if (url.isEmpty()) return;
        ImageLoader loader = VolleySingleton.getInstance(activity.getApplicationContext()).getImageLoader();
        loader.get(url, new ImageLoader.ImageListener() {
            @Override
            public void onResponse(ImageLoader.ImageContainer response, boolean isImmediate) {
                Bitmap bitmap = response.getBitmap();
                if (bitmap != null && (stillWanted == null || stillWanted.check())) {   // null bitmap = "still loading"
                    view.setImageBitmap(bitmap);
                }
            }

            @Override
            public void onErrorResponse(VolleyError error) {
                // say which file failed, but only under the big picture
                if (view == image && (stillWanted == null || stillWanted.check())) note(StockPhotos.failed(url));
            }
        }, size, size);
    }
}
