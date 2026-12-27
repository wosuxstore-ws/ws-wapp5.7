package com.wl.orders;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The stickers of a purchase still to be scanned: QR icon with its number, four to a row. */
final class QrTiles {
    static void fill(LinearLayout into, QrItem item) {
        Context c = into.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        into.removeAllViews();
        List<String> left = new ArrayList<>(item.series());
        left.removeAll(item.scannedIds);
        LinearLayout row = null;
        for (int i = 0; i < left.size(); i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(c);
                row.setWeightSum(4);   // a short last row keeps the same tile width
                into.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(0, (int) (12 * dp), 0, 0);
            ImageView icon = new ImageView(c);
            icon.setImageResource(R.drawable.ic_qr_tile);
            tile.addView(icon, new LinearLayout.LayoutParams((int) (56 * dp), (int) (56 * dp)));
            TextView code = new TextView(c);
            code.setText(left.get(i));
            code.setTextSize(12);
            code.setGravity(Gravity.CENTER);
            code.setTextColor(c.getColor(R.color.home_title));
            tile.addView(code);
            row.addView(tile, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
}
