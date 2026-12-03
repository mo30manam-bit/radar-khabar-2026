package ir.chosenone.qrsaver;

import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Button;
import android.graphics.Color;

/**
 * App-owned scanner activity. If the embedded scanner fails during startup,
 * keep the process alive and expose the exception so the issue can be fixed
 * against the actual Android/device error rather than guessing.
 */
public class QRScanActivity extends com.journeyapps.barcodescanner.CaptureActivity {
    private boolean scannerFailed = false;

    @Override
    protected void onCreate(Bundle state) {
        try {
            super.onCreate(state);
        } catch (Throwable error) {
            showScannerError("شروع اسکنر ناموفق بود", error);
        }
    }

    @Override
    protected void onResume() {
        if (scannerFailed) return;
        try {
            super.onResume();
        } catch (Throwable error) {
            showScannerError("فعال‌سازی دوربین ناموفق بود", error);
        }
    }

    @Override
    protected void onPause() {
        if (scannerFailed) {
            super.onPause();
            return;
        }
        try {
            super.onPause();
        } catch (Throwable error) {
            showScannerError("توقف دوربین با خطا روبه‌رو شد", error);
        }
    }

    private void showScannerError(String title, Throwable error) {
        scannerFailed = true;
        StringBuilder details = new StringBuilder();
        details.append(title).append("\n\n");
        details.append(error.getClass().getName()).append(": ");
        details.append(error.getMessage() == null ? "(بدون توضیح)" : error.getMessage());
        for (StackTraceElement line : error.getStackTrace()) {
            details.append("\n at ").append(line.toString());
        }

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(28, 36, 28, 28);
        layout.setBackgroundColor(Color.rgb(8, 15, 27));
        TextView heading = new TextView(this);
        heading.setText("اسکنر اجرا نشد");
        heading.setTextSize(22);
        heading.setTextColor(Color.WHITE);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        heading.setGravity(Gravity.RIGHT);
        layout.addView(heading);

        TextView message = new TextView(this);
        message.setText(details.toString());
        message.setTextSize(12);
        message.setTextColor(Color.rgb(204, 221, 235));
        message.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
        message.setTextIsSelectable(true);
        message.setPadding(0, 20, 0, 20);
        layout.addView(message, new LinearLayout.LayoutParams(-1, -2));

        Button copy = new Button(this);
        copy.setText("کپی گزارش خطا");
        copy.setOnClickListener(v -> {
            ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            manager.setPrimaryClip(ClipData.newPlainText("QR scanner crash", details.toString()));
            android.widget.Toast.makeText(this, "گزارش خطا کپی شد", android.widget.Toast.LENGTH_LONG).show();
        });
        layout.addView(copy, new LinearLayout.LayoutParams(-1, -2));

        Button close = new Button(this);
        close.setText("بازگشت");
        close.setOnClickListener(v -> finish());
        layout.addView(close, new LinearLayout.LayoutParams(-1, -2));
        scroll.addView(layout);
        setContentView(scroll);
    }
}
