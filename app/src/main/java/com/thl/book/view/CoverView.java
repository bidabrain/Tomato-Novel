package com.thl.book.view;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatImageView;

import com.thl.reader.util.UiTheme;

/** 书籍封面：高度固定为宽度的 4/3；墨水屏模式下显示成黑白。 */
public class CoverView extends AppCompatImageView {

    public CoverView(Context context, AttributeSet attrs) {
        super(context, attrs);
        if (!isInEditMode() && UiTheme.isEink(context)) {
            ColorMatrix gray = new ColorMatrix();
            gray.setSaturation(0);
            setColorFilter(new ColorMatrixColorFilter(gray));
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(width * 4 / 3, MeasureSpec.EXACTLY));
    }
}
