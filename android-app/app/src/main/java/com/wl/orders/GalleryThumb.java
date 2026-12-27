package com.wl.orders;

import android.content.Context;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** One small square photo in the left-hand column of a product popup. */
final class GalleryThumb {
    static ImageView create(Context context) {
        float dp = context.getResources().getDisplayMetrics().density;
        ImageView thumb = new ImageView(context);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams((int) (56 * dp), (int) (56 * dp));
        size.bottomMargin = (int) (8 * dp);
        thumb.setLayoutParams(size);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackgroundResource(R.drawable.bg_gallery_thumb);
        thumb.setForeground(context.getDrawable(R.drawable.fg_gallery_thumb));
        thumb.setClipToOutline(true);
        return thumb;
    }
}
