package com.example.wallet;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.android.material.textfield.TextInputLayout;

public class SendActivity extends AppCompatActivity {
    private TextInputLayout recipientAddressInputLayout;
    private TextInputLayout amountInputLayout;
    private Button sendConfirmButton;
    private ActivityResultLauncher<String> requestPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_send);

        recipientAddressInputLayout = findViewById(R.id.recipientAddressInputLayout);
        amountInputLayout = findViewById(R.id.amountInputLayout);
        sendConfirmButton = findViewById(R.id.sendConfirmButton);

        requestPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            if (isGranted) {
                Toast.makeText(this, "Разрешение на камеру предоставлено", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Разрешение на камеру не предоставлено. Сканирование недоступно.", Toast.LENGTH_SHORT).show();
            }
        });

        recipientAddressInputLayout.setEndIconOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.CAMERA);
            } else {
                startCustomScan();
            }
        });

        sendConfirmButton.setOnClickListener(v -> {
            String recipientAddress = recipientAddressInputLayout.getEditText().getText().toString().trim();
            String amountStr = amountInputLayout.getEditText().getText().toString().trim();

            if (recipientAddress.isEmpty() || !recipientAddress.startsWith("0x") || recipientAddress.length() != 42) {
                Toast.makeText(this, "Неверный адрес получателя", Toast.LENGTH_SHORT).show();
                return;
            }

            if (amountStr.isEmpty()) {
                Toast.makeText(this, "Введите сумму", Toast.LENGTH_SHORT).show();
                return;
            }

            Toast.makeText(this, "Отправка подтверждена", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void startCustomScan() {
        startActivity(new android.content.Intent(this, CustomScannerActivity.class));
    }

    void processScannedQR(String qrResult) {
        String recipientAddress = null;
        String amountStr = null;

        String[] params = qrResult.split("&");
        for (String param : params) {
            if (param.startsWith("to=")) {
                recipientAddress = param.substring(3).trim();
            } else if (param.startsWith("amount=")) {
                amountStr = param.substring(7).trim();
            }
        }

        if (recipientAddress != null && amountStr != null) {
            try {
                if (!recipientAddress.startsWith("0x") || recipientAddress.length() != 42) {
                    Toast.makeText(this, "Неверный формат адреса получателя", Toast.LENGTH_SHORT).show();
                    return;
                }

                Float amount = Float.parseFloat(amountStr);
                if (amount <= 0) {
                    Toast.makeText(this, "Сумма должна быть больше 0", Toast.LENGTH_SHORT).show();
                    return;
                }

                recipientAddressInputLayout.getEditText().setText(recipientAddress);
                amountInputLayout.getEditText().setText(amountStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Ошибка обработки суммы из QR-кода", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "QR-код не содержит данных для транзакции (ожидается to=<адрес>&amount=<сумма>)", Toast.LENGTH_SHORT).show();
        }
    }
}
