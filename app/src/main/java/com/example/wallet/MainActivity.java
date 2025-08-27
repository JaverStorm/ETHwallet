package com.example.wallet;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.example.wallet.databinding.ActivityMainBinding;
import com.google.android.material.textfield.TextInputEditText;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;

import java.io.File;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS_NAME = "WalletPrefs";
    private static final String PREF_PASSWORD_KEY = "wallet_password";
    private static final String PREF_MNEMONIC_KEY = "wallet_mnemonic";
    private static final String LEGACY_PASSWORD = "your-password";
    private static final String TAG = "MainActivity";
    private static final int CAMERA_PERMISSION_CODE = 100;

    private WalletManager walletManager;
    private TextView walletAddressTextView;
    private TextView walletBalanceTextView;
    private TextView walletValueTextView;
    private TextInputEditText recipientAddressEditText;
    private TextInputEditText amountEditText;
    private Button createQRButton;
    private Button sendButton;
    private Button confirmSendButton;
    private Button showMnemonicButton;
    private Button restoreWalletButton;
    private Button refreshHistoryButton;
    private Button generateQRConfirmButton;
    private Button scanQRButton;
    private ProgressBar progressBar;
    private LinearLayout sendFormLayout;
    private LinearLayout qrFormLayout;
    private ImageView qrCodeImageView;
    private Credentials credentials;
    private ConstraintLayout cardContent;
    private ActivityMainBinding binding;
    private TransactionAdapter transactionAdapter;
    private RecyclerView transactionRecyclerView;
    private ActivityResultLauncher<String> requestPermissionLauncher;
    private ActivityResultLauncher<ScanOptions> scanLauncher;
    private String walletAddress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        walletAddressTextView = findViewById(R.id.walletAddressTextView);
        walletBalanceTextView = findViewById(R.id.walletBalanceTextView);
        walletValueTextView = findViewById(R.id.walletValueTextView);
        recipientAddressEditText = findViewById(R.id.recipientAddressEditText);
        amountEditText = findViewById(R.id.amountEditText);
        createQRButton = findViewById(R.id.createQRButton);
        sendButton = findViewById(R.id.sendButton);
        confirmSendButton = findViewById(R.id.sendConfirmButton);
        showMnemonicButton = findViewById(R.id.showMnemonicButton);
        restoreWalletButton = findViewById(R.id.restoreWalletButton);
        refreshHistoryButton = findViewById(R.id.refreshHistoryButton);
        generateQRConfirmButton = findViewById(R.id.generateQRConfirmButton);
        scanQRButton = findViewById(R.id.scanQRButton);
        progressBar = findViewById(R.id.progressBar);
        sendFormLayout = findViewById(R.id.sendFormLayout);
        qrFormLayout = findViewById(R.id.qrFormLayout);
        qrCodeImageView = findViewById(R.id.qrCodeImageView);
        cardContent = findViewById(R.id.cardContent);
        transactionRecyclerView = findViewById(R.id.transactionRecyclerView);
        walletManager = new WalletManager(this);

        transactionAdapter = new TransactionAdapter(new ArrayList<>(), "");
        transactionRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        transactionRecyclerView.setAdapter(transactionAdapter);

        Log.d(TAG, "RecyclerView инициализирован, адаптер установлен");

        requestPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            if (isGranted) {
                Toast.makeText(this, "Разрешение на камеру предоставлено", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Разрешение на камеру не предоставлено. Некоторые функции могут быть недоступны.", Toast.LENGTH_SHORT).show();
            }
        });

        scanLauncher = registerForActivityResult(new ScanContract(), result -> {
            if (result.getContents() != null) {
                processScannedQR(result.getContents());
            }
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }

        migrateAndLoadWallet();

        createQRButton.setOnClickListener(v -> {
            String walletAddress = walletAddressTextView.getText().toString();
            Intent intent = new Intent(MainActivity.this, QRDisplayActivity.class);
            intent.putExtra("wallet_address", walletAddress);
            startActivity(intent);
        });

        sendButton.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SendActivity.class);
            startActivity(intent);
        });

        confirmSendButton.setOnClickListener(v -> {
            String recipientAddress = recipientAddressEditText.getText().toString().trim();
            String amountStr = amountEditText.getText().toString().trim();

            if (recipientAddress.isEmpty() || !recipientAddress.startsWith("0x") || recipientAddress.length() != 42) {
                Toast.makeText(this, "Неверный адрес получателя", Toast.LENGTH_SHORT).show();
                return;
            }

            if (amountStr.isEmpty()) {
                Toast.makeText(this, "Введите сумму", Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                BigDecimal amount = new BigDecimal(amountStr);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    Toast.makeText(this, "Сумма должна быть больше 0", Toast.LENGTH_SHORT).show();
                    return;
                }

                sendTransaction(recipientAddress, amount);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Неверный формат суммы", Toast.LENGTH_SHORT).show();
            }
        });

        binding.cardContent.post(() -> {
            int contentHeight = binding.cardContent.getHeight();
            int contentWidth = binding.cardContent.getWidth();
            if (contentHeight == 0) {
                contentHeight = (int) (150 * getResources().getDisplayMetrics().density);
            }
            if (contentWidth == 0) {
                contentWidth = (int) (300 * getResources().getDisplayMetrics().density);
            }

            float marginBottomBalance = contentHeight * 0.10f;
            float marginBottomValue = contentHeight * 0.20f;
            float marginBottomAddress = contentHeight * 0.30f;
            float marginStart = contentWidth * 0.05f;

            ConstraintLayout.LayoutParams balanceParams = (ConstraintLayout.LayoutParams) binding.walletBalanceTextView.getLayoutParams();
            balanceParams.bottomMargin = (int) marginBottomBalance;
            balanceParams.setMarginStart((int) marginStart);
            binding.walletBalanceTextView.setLayoutParams(balanceParams);

            ConstraintLayout.LayoutParams valueParams = (ConstraintLayout.LayoutParams) binding.walletValueTextView.getLayoutParams();
            valueParams.bottomMargin = (int) marginBottomValue;
            valueParams.setMarginStart((int) marginStart);
            binding.walletValueTextView.setLayoutParams(valueParams);

            ConstraintLayout.LayoutParams addressParams = (ConstraintLayout.LayoutParams) binding.walletAddressTextView.getLayoutParams();
            addressParams.bottomMargin = (int) marginBottomAddress;
            addressParams.setMarginStart((int) marginStart);
            binding.walletAddressTextView.setLayoutParams(addressParams);

            Log.d(TAG, "cardContent height: " + contentHeight + ", width: " + contentWidth +
                    ", margins: balance(bottom=" + marginBottomBalance + ", start=" + marginStart +
                    "), value(bottom=" + marginBottomValue + ", start=" + marginStart +
                    "), address(bottom=" + marginBottomAddress + ", start=" + marginStart + ")");
        });

        showMnemonicButton.setOnClickListener(v -> {
            String mnemonic = getStoredMnemonic();
            if (mnemonic != null) {
                new AlertDialog.Builder(this)
                        .setTitle("Мнемоническая фраза")
                        .setMessage(mnemonic + "\n\nСохраните в безопасном месте!")
                        .setPositiveButton("ОК", null)
                        .show();
            } else {
                Toast.makeText(this, "Мнемоническая фраза не найдена", Toast.LENGTH_SHORT).show();
            }
        });

        restoreWalletButton.setOnClickListener(v -> {
            EditText input = new EditText(this);
            new AlertDialog.Builder(this)
                    .setTitle("Восстановить кошелек")
                    .setMessage("Введите мнемоническую фразу (12 слов)")
                    .setView(input)
                    .setPositiveButton("Восстановить", (dialog, which) -> {
                        String mnemonic = input.getText().toString().trim();
                        restoreWallet(mnemonic);
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        });

        refreshHistoryButton.setOnClickListener(v -> refreshTransactionHistory());

        scanQRButton.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.CAMERA);
            } else {
                startScan();
            }
        });

        findViewById(R.id.recipientAddressEditText).setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.CAMERA);
            } else {
                startScan();
            }
        });
    }

    private void migrateAndLoadWallet() {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                File walletDir = getFilesDir();
                File walletFile = new File(walletDir, WalletManager.WALLET_FILE_NAME);
                Log.d(TAG, "Проверка файла кошелька: " + walletFile.getAbsolutePath() + ", существует: " + walletFile.exists() + ", читаем: " + walletFile.canRead());

                if (!walletFile.exists() || !walletFile.canRead()) {
                    Log.d(TAG, "Файл кошелька отсутствует или не читаем, создание нового");
                    createNewWallet();
                    return;
                }

                String password = tryLoadWallet(walletFile);
                if (password == null) {
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        showManualPasswordDialog(walletFile);
                    });
                    return;
                }

                credentials = walletManager.loadOrCreateWallet(password, walletDir, false);
                walletAddress = credentials.getAddress();
                BigDecimal balance = walletManager.checkBalance(walletAddress);
                BigDecimal valueInUSD = calculateValueInUSD(balance);

                String mnemonic = getStoredMnemonic();
                if (mnemonic == null) {
                    mnemonic = walletManager.getLastGeneratedMnemonic();
                    if (mnemonic != null) {
                        saveMnemonic(mnemonic);
                    }
                }

                List<Transaction> transactions = walletManager.getLocalTransactions();
                Log.d(TAG, "Загружено локальных транзакций: " + transactions.size());

                runOnUiThread(() -> {
                    walletAddressTextView.setText(walletAddress);
                    walletBalanceTextView.setText(String.format("%.4f ETH", balance));
                    walletValueTextView.setText("$" + String.format("%.2f", valueInUSD));
                    transactionAdapter = new TransactionAdapter(transactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + transactions.size() + " транзакциями");
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Кошелек загружен", Toast.LENGTH_SHORT).show();
                    refreshTransactionHistory();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка миграции/загрузки кошелька: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Ошибка загрузки кошелька: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    showRecoverOption();
                });
            }
        }).start();
    }

    private String tryLoadWallet(File walletFile) {
        try {
            Log.d(TAG, "Попытка загрузки с фиксированным паролем: " + LEGACY_PASSWORD);
            WalletUtils.loadCredentials(LEGACY_PASSWORD, walletFile);
            saveWalletPassword(LEGACY_PASSWORD);
            return LEGACY_PASSWORD;
        } catch (Exception e) {
            Log.w(TAG, "Фиксированный пароль не подошел: " + e.getMessage());
        }

        String legacyPassword = getLegacyWalletPassword();
        if (legacyPassword != null) {
            try {
                Log.d(TAG, "Попытка загрузки с паролем из SharedPreferences: " + legacyPassword);
                WalletUtils.loadCredentials(legacyPassword, walletFile);
                saveWalletPassword(legacyPassword);
                return legacyPassword;
            } catch (Exception e) {
                Log.w(TAG, "Пароль из SharedPreferences не подошел: " + e.getMessage());
            }
        }

        String currentPassword = getWalletPassword();
        if (currentPassword != null) {
            try {
                Log.d(TAG, "Попытка загрузки с паролем из EncryptedSharedPreferences: " + currentPassword);
                WalletUtils.loadCredentials(currentPassword, walletFile);
                return currentPassword;
            } catch (Exception e) {
                Log.w(TAG, "Пароль из EncryptedSharedPreferences не подошел: " + e.getMessage());
            }
        }

        return null;
    }

    private void showManualPasswordDialog(File walletFile) {
        EditText input = new EditText(this);
        new AlertDialog.Builder(this)
                .setTitle("Введите пароль")
                .setMessage("Введите пароль старого кошелька")
                .setView(input)
                .setPositiveButton("ОК", (dialog, which) -> {
                    String password = input.getText().toString().trim();
                    if (password.isEmpty()) {
                        Toast.makeText(MainActivity.this, "Пароль не может быть пустым", Toast.LENGTH_SHORT).show();
                        showRecoverOption();
                        return;
                    }
                    tryLoadWithManualPassword(walletFile, password);
                })
                .setNegativeButton("Восстановить", (dialog, which) -> showRecoverOption())
                .setCancelable(false)
                .show();
    }

    private void tryLoadWithManualPassword(File walletFile, String password) {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                credentials = WalletUtils.loadCredentials(password, walletFile);
                walletAddress = credentials.getAddress(); // Сохраняем адрес кошелька
                BigDecimal balance = walletManager.checkBalance(walletAddress);
                BigDecimal valueInUSD = calculateValueInUSD(balance);
                saveWalletPassword(password);

                List<Transaction> transactions = walletManager.getLocalTransactions();
                Log.d(TAG, "Загружено локальных транзакций после ручной загрузки: " + transactions.size());

                runOnUiThread(() -> {
                    walletAddressTextView.setText(walletAddress);
                    walletBalanceTextView.setText(String.format("%.4f ETH", balance));
                    walletValueTextView.setText("$" + String.format("%.2f", valueInUSD));
                    transactionAdapter = new TransactionAdapter(transactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + transactions.size() + " транзакциями после ручной загрузки");
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Кошелек загружен", Toast.LENGTH_SHORT).show();
                    refreshTransactionHistory();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка загрузки: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Неверный пароль или файл", Toast.LENGTH_LONG).show();
                    showRecoverOption();
                });
            }
        }).start();
    }

    private void sendTransaction(String recipientAddress, BigDecimal amount) {
        progressBar.setVisibility(View.VISIBLE);
        sendButton.setEnabled(false);

        new Thread(() -> {
            try {
                String txHash = walletManager.sendTransaction(credentials, recipientAddress, amount);
                BigDecimal newBalance = walletManager.checkBalance(walletAddress);
                BigDecimal valueInUSD = calculateValueInUSD(newBalance);

                List<Transaction> transactions = walletManager.getLocalTransactions();
                Log.d(TAG, "Загружено локальных транзакций после транзакции: " + transactions.size());

                runOnUiThread(() -> {
                    walletBalanceTextView.setText(String.format("%.4f ETH", newBalance));
                    walletValueTextView.setText("$" + String.format("%.2f", valueInUSD));
                    recipientAddressEditText.setText("");
                    amountEditText.setText("");
                    transactionAdapter = new TransactionAdapter(transactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + transactions.size() + " транзакциями после отправки");
                    progressBar.setVisibility(View.GONE);
                    sendButton.setEnabled(true);
                    Toast.makeText(MainActivity.this, "Транзакция отправлена", Toast.LENGTH_SHORT).show();
                    refreshTransactionHistory();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка транзакции: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    sendButton.setEnabled(true);
                    Toast.makeText(MainActivity.this, "Ошибка транзакции: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void restoreWallet(String mnemonic) {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                File walletDir = getFilesDir();
                String password = getWalletPassword();
                if (password == null) {
                    password = generateSecurePassword();
                    saveWalletPassword(password);
                }

                credentials = walletManager.restoreWallet(mnemonic, password, walletDir);
                walletAddress = credentials.getAddress();
                BigDecimal balance = walletManager.checkBalance(walletAddress);
                BigDecimal valueInUSD = calculateValueInUSD(balance);
                saveMnemonic(mnemonic);


                List<Transaction> transactions = walletManager.getLocalTransactions();
                Log.d(TAG, "Загружено локальных транзакций после восстановления: " + transactions.size());

                runOnUiThread(() -> {
                    walletAddressTextView.setText(walletAddress);
                    walletBalanceTextView.setText(String.format("%.4f ETH", balance));
                    walletValueTextView.setText("$" + String.format("%.2f", valueInUSD));
                    transactionAdapter = new TransactionAdapter(transactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + transactions.size() + " транзакциями после восстановления");
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Кошелек восстановлен", Toast.LENGTH_SHORT).show();
                    refreshTransactionHistory();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка восстановления: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void refreshTransactionHistory() {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                List<Transaction> transactions;
                if (credentials != null) {
                    transactions = walletManager.getLocalTransactions();
                    Log.d(TAG, "Локальных транзакций до синхронизации: " + transactions.size());
                    walletManager.syncTransactions(walletAddress);
                    transactions = walletManager.getLocalTransactions();
                    Log.d(TAG, "Локальных транзакций после синхронизации: " + transactions.size());
                } else {
                    transactions = new ArrayList<>();
                    Log.d(TAG, "Кошелек не инициализирован, транзакции пустые");
                }
                List<Transaction> finalTransactions = transactions;
                runOnUiThread(() -> {
                    transactionAdapter = new TransactionAdapter(finalTransactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + finalTransactions.size() + " транзакциями");
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, credentials != null ? "История обновлена" : "Кошелек не инициализирован", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка обновления: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void showRecoverOption() {
        new AlertDialog.Builder(this)
                .setTitle("Ошибка загрузки")
                .setMessage("Не удалось загрузить кошелек. Восстановить или создать новый?")
                .setPositiveButton("Восстановить", (dialog, which) -> {
                    EditText input = new EditText(this);
                    new AlertDialog.Builder(this)
                            .setTitle("Восстановить")
                            .setMessage("Введите мнемоническую фразу")
                            .setView(input)
                            .setPositiveButton("Восстановить", (d, w) -> {
                                String mnemonic = input.getText().toString().trim();
                                restoreWallet(mnemonic);
                            })
                            .setNegativeButton("Отмена", null)
                            .show();
                })
                .setNegativeButton("Создать новый", (dialog, which) -> {
                    createNewWallet();
                })
                .setCancelable(false)
                .show();
    }

    private void createNewWallet() {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                File walletDir = getFilesDir();
                String password = generateSecurePassword();
                saveWalletPassword(password);
                Log.d(TAG, "Создание нового кошелька");

                credentials = walletManager.loadOrCreateWallet(password, walletDir, true);
                walletAddress = credentials.getAddress();
                BigDecimal balance = walletManager.checkBalance(walletAddress);
                BigDecimal valueInUSD = calculateValueInUSD(balance);
                String mnemonic = walletManager.getLastGeneratedMnemonic();
                if (mnemonic != null) {
                    saveMnemonic(mnemonic);
                }


                List<Transaction> transactions = walletManager.getLocalTransactions();
                Log.d(TAG, "Загружено локальных транзакций после создания кошелька: " + transactions.size());

                runOnUiThread(() -> {
                    walletAddressTextView.setText(walletAddress);
                    walletBalanceTextView.setText(String.format("%.4f ETH", balance));
                    walletValueTextView.setText("$" + String.format("%.2f", valueInUSD));
                    transactionAdapter = new TransactionAdapter(transactions, walletAddress);
                    transactionRecyclerView.setAdapter(transactionAdapter);
                    Log.d(TAG, "Обновлен адаптер с " + transactions.size() + " транзакциями после создания кошелька");
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Новый кошелек создан", Toast.LENGTH_SHORT).show();
                    refreshTransactionHistory();
                });
            } catch (Exception e) {
                Log.e(TAG, "Ошибка создания: " + e.getMessage(), e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private String getLegacyWalletPassword() {
        SharedPreferences legacyPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String password = legacyPrefs.getString(PREF_PASSWORD_KEY, null);
        if (password != null) {
            Log.d(TAG, "Найден старый пароль");
            try {
                MasterKey masterKey = new MasterKey.Builder(this)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();
                SharedPreferences prefs = EncryptedSharedPreferences.create(
                        this, PREFS_NAME, masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
                prefs.edit().putString(PREF_PASSWORD_KEY, password).apply();
                legacyPrefs.edit().clear().apply();
                Log.d(TAG, "Пароль мигрирован");
            } catch (Exception e) {
                Log.e(TAG, "Ошибка миграции: " + e.getMessage(), e);
            }
        }
        return password;
    }

    private String getStoredMnemonic() {
        SharedPreferences legacyPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String mnemonic = legacyPrefs.getString(PREF_MNEMONIC_KEY, null);
        if (mnemonic != null) {
            Log.d(TAG, "Найдена мнемоническая фраза");
            try {
                MasterKey masterKey = new MasterKey.Builder(this)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();
                SharedPreferences prefs = EncryptedSharedPreferences.create(
                        this, PREFS_NAME, masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
                prefs.edit().putString(PREF_MNEMONIC_KEY, mnemonic).apply();
                legacyPrefs.edit().remove(PREF_MNEMONIC_KEY).apply();
                Log.d(TAG, "Мнемоническая фраза мигрирована");
            } catch (Exception e) {
                Log.e(TAG, "Ошибка миграции: " + e.getMessage(), e);
            }
            return mnemonic;
        }

        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            SharedPreferences prefs = EncryptedSharedPreferences.create(
                    this, PREFS_NAME, masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            mnemonic = prefs.getString(PREF_MNEMONIC_KEY, null);
            Log.d(TAG, "Мнемоническая фраза: " + (mnemonic != null ? "существует" : "не найдена"));
            return mnemonic;
        } catch (Exception e) {
            Log.e(TAG, "Ошибка получения: " + e.getMessage(), e);
            return null;
        }
    }

    private String getWalletPassword() {
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            SharedPreferences prefs = EncryptedSharedPreferences.create(
                    this, PREFS_NAME, masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            String password = prefs.getString(PREF_PASSWORD_KEY, null);
            if (password == null) {
                password = generateSecurePassword();
                prefs.edit().putString(PREF_PASSWORD_KEY, password).apply();
                Log.d(TAG, "Сгенерирован новый пароль");
            }
            return password;
        } catch (Exception e) {
            Log.e(TAG, "Ошибка получения пароля: " + e.getMessage(), e);
            return null;
        }
    }

    private void saveWalletPassword(String password) {
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            SharedPreferences prefs = EncryptedSharedPreferences.create(
                    this, PREFS_NAME, masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            prefs.edit().putString(PREF_PASSWORD_KEY, password).apply();
            Log.d(TAG, "Пароль сохранен");
        } catch (Exception e) {
            Log.e(TAG, "Ошибка сохранения: " + e.getMessage(), e);
        }
    }

    private void saveMnemonic(String mnemonic) {
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            SharedPreferences prefs = EncryptedSharedPreferences.create(
                    this, PREFS_NAME, masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            prefs.edit().putString(PREF_MNEMONIC_KEY, mnemonic).apply();
            Log.d(TAG, "Мнемоническая фраза сохранена");
        } catch (Exception e) {
            Log.e(TAG, "Ошибка сохранения: " + e.getMessage(), e);
        }
    }

    private String generateSecurePassword() {
        byte[] randomBytes = new byte[16];
        new SecureRandom().nextBytes(randomBytes);
        return Base64.getEncoder().encodeToString(randomBytes).substring(0, 16);
    }

    private BigDecimal calculateValueInUSD(BigDecimal balanceInETH) {
        BigDecimal ethPriceInUSD = new BigDecimal("2500.00");
        return balanceInETH.multiply(ethPriceInUSD).setScale(2, BigDecimal.ROUND_HALF_UP);
    }



    private void startScan() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        options.setPrompt("Сканируйте QR-код");
        options.setBeepEnabled(false);
        options.setOrientationLocked(false);
        scanLauncher.launch(options);
    }

    private void processScannedQR(String qrResult) {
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

                BigDecimal amount = new BigDecimal(amountStr);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    Toast.makeText(this, "Сумма должна быть больше 0", Toast.LENGTH_SHORT).show();
                    return;
                }

                recipientAddressEditText.setText(recipientAddress);
                amountEditText.setText(amountStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Ошибка обработки суммы из QR-кода", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "QR-код не содержит данных для транзакции (ожидается to=<адрес>&amount=<сумма>)", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (walletManager != null) {
            walletManager.shutdown();
        }
    }
}