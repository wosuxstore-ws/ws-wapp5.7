package com.wl.orders;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/** A box that is always as tall as it is wide, on every screen size. */
public class SquareFrameLayout extends FrameLayout {
    public SquareFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int side = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec), MeasureSpec.EXACTLY);
        super.onMeasure(side, side);
    }
}
