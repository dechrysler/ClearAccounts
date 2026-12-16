package es.upm.clearaccounts.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.repository.MonthSummary;

/**
 * Gráfico circular («donut») del gasto por categoría, dibujado a mano con Canvas en vez de
 * usar una librería. Cada porción es un arco proporcional a lo gastado en esa categoría.
 *
 * Es una vista propia: extiende View y sobrescribe onDraw(), que Android llama cada vez que
 * hay que pintarla. Tras cambiar los datos se llama a invalidate() para que se repinte.
 */
public class DonutChartView extends View {

    private static final float STROKE_RATIO = 0.22f; // grosor del anillo respecto al tamaño
    private static final int EMPTY_COLOR = Color.parseColor("#DCE7E2");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final List<MonthSummary.Slice> slices = new ArrayList<>();

    public DonutChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
    }

    /** Cambia los datos y pide a Android que vuelva a dibujar la vista. */
    public void setSlices(List<MonthSummary.Slice> newSlices) {
        slices.clear();
        slices.addAll(newSlices);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(),
                getHeight() - getPaddingTop() - getPaddingBottom());
        float stroke = size * STROKE_RATIO;
        paint.setStrokeWidth(stroke);
        float left = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight() - size) / 2f;
        float top = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom() - size) / 2f;
        // El trazo se dibuja centrado en el borde: encogemos medio grosor para que no se corte.
        bounds.set(left + stroke / 2, top + stroke / 2, left + size - stroke / 2, top + size - stroke / 2);

        long total = 0;
        for (MonthSummary.Slice slice : slices) {
            total += slice.getAmountCents();
        }
        if (total <= 0) {
            paint.setColor(EMPTY_COLOR);
            canvas.drawArc(bounds, 0, 360, false, paint);
            return;
        }
        float start = -90f; // empezamos arriba, como las agujas del reloj
        for (MonthSummary.Slice slice : slices) {
            float sweep = 360f * slice.getAmountCents() / total;
            paint.setColor(parseColor(slice.getColorHex()));
            canvas.drawArc(bounds, start, sweep, false, paint);
            start += sweep;
        }
    }

    private static int parseColor(String hex) {
        try {
            return Color.parseColor(hex);
        } catch (IllegalArgumentException | NullPointerException e) {
            return Color.GRAY;
        }
    }
}
