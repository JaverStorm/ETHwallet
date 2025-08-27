package com.example.wallet;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

public class QRDisplayActivity extends AppCompatActivity {
    private static final String TAG = "QRDisplayActivity";
    private ImageView qrCodeImageView;
    private MaterialCardView qrCardView;
    private String walletAddress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qr_display);

        qrCodeImageView = findViewById(R.id.qrCodeImageView);
        qrCardView = findViewById(R.id.qrCardView);
        LinearLayout copyButton = findViewById(R.id.copyButton);
        LinearLayout sumButton = findViewById(R.id.sumButton);
        LinearLayout shareButton = findViewById(R.id.shareButton);

        walletAddress = getIntent().getStringExtra("wallet_address");
        if (walletAddress == null || walletAddress.trim().isEmpty()) {
            Toast.makeText(this, "Адрес кошелька не найден", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        adjustSizes();

        generateQRCode(walletAddress);

        copyButton.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Wallet Address", walletAddress);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Адрес скопирован", Toast.LENGTH_SHORT).show();
        });

        sumButton.setOnClickListener(v -> {
            Toast.makeText(this, "Функция суммы пока не реализована", Toast.LENGTH_SHORT).show();
        });

        shareButton.setOnClickListener(v -> {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, "Мой кошелек: " + walletAddress);
            startActivity(Intent.createChooser(shareIntent, "Поделиться адресом"));
        });
    }

    private void adjustSizes() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;

        double screenArea = screenWidth * screenHeight;
        double targetArea = screenArea * 0.3;
        int qrSize = (int) Math.sqrt(targetArea * 0.8);
        qrSize = Math.max(qrSize, 200);
        qrSize = Math.min(qrSize, Math.min(screenWidth, screenHeight) - 64);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(qrSize, qrSize);
        cardParams.gravity = android.view.Gravity.CENTER;
        qrCardView.setLayoutParams(cardParams);


    }

    private void generateQRCode(String data) {
        try {
            if (data == null || data.trim().isEmpty()) {

                Toast.makeText(this, "Ошибка: данные для QR-кода пусты", Toast.LENGTH_SHORT).show();
                return;
            }

            int qrSize = qrCardView.getLayoutParams().width;

            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(data, BarcodeFormat.QR_CODE, qrSize, qrSize);
            int width = bitMatrix.getWidth();
            int height = bitMatrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                int offset = y * width;
                for (int x = 0; x < width; x++) {
                    pixels[offset + x] = bitMatrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
                }
            }

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            qrCodeImageView.setImageBitmap(bitmap);
        } catch (WriterException e) {
            Toast.makeText(this, "Ошибка генерации QR-кода: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Неожиданная ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}