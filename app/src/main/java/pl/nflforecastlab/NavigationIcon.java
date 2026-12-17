package pl.nflforecastlab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class NavigationIcon extends View {
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int tab;

    NavigationIcon(Context context, int tab, int color) {
        super(context);
        this.tab = tab;
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.7f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float side = Math.min(getWidth(), getHeight());
        canvas.save();
        canvas.translate((getWidth() - side) / 2, (getHeight() - side) / 2);
        canvas.scale(side / 24, side / 24);
        switch (tab) {
            case 0:
                canvas.drawRoundRect(3, 5, 21, 21, 3, 3, stroke);
                canvas.drawLine(3, 10, 21, 10, stroke);
                canvas.drawLine(8, 3, 8, 7, stroke);
                canvas.drawLine(16, 3, 16, 7, stroke);
                break;
            case 1:
                canvas.drawRoundRect(3, 4, 21, 20, 3, 3, stroke);
                canvas.drawLine(7, 9, 17, 9, stroke);
                canvas.drawLine(7, 14, 11, 14, stroke);
                canvas.drawLine(14, 14, 17, 14, stroke);
                break;
            case 2:
                canvas.drawLine(4, 20, 20, 20, stroke);
                canvas.drawLine(6, 16, 6, 12, stroke);
                canvas.drawLine(12, 16, 12, 8, stroke);
                canvas.drawLine(18, 16, 18, 4, stroke);
                break;
            case 3:
                canvas.drawCircle(12, 12, 9, stroke);
                canvas.drawLine(12, 11, 12, 16, stroke);
                canvas.drawPoint(12, 8, stroke);
                break;
            default:
                break;
        }
        canvas.restore();
    }
}

