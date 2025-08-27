package com.example.wallet;

import org.bitcoinj.crypto.MnemonicCode;
import org.bitcoinj.crypto.MnemonicException;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.WalletUtils;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthGetBalance;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.Transfer;
import org.web3j.utils.Convert;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.io.File;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Base64;
import java.security.Security;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public class EthereumWallet {
    private static final String INFURA_URL = "https://sepolia.infura.io/v3/2c270aa573a7460ab47457380af18087";
    private static final String ETHERSCAN_API_URL = "https://api-sepolia.etherscan.io/";
    private static final String ETHERSCAN_API_KEY = "S1SVQPSCDA48Q7XQEGTNIRQNFRUD4B51GP";
    private static final String PREFS_NAME = "WalletPrefs";
    private static final String PREF_PASSWORD_KEY = "wallet_password";
    private static final String PREF_MNEMONIC_KEY = "wallet_mnemonic";
    private static final String WALLET_FILE_NAME = "wallet.json";
    private static final String DEFAULT_PASSWORD = "password";
    private Web3j web3j;
    private EtherscanApi etherscanApi;
    private String lastGeneratedMnemonic;
    private List<Transaction> transactionHistory;
    private Context context;

    static {
        Security.removeProvider("BC");
        Security.addProvider(new BouncyCastleProvider());
    }

    public EthereumWallet(Context context) {
        this.context = context;
        web3j = Web3j.build(new HttpService(INFURA_URL));
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(ETHERSCAN_API_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        etherscanApi = retrofit.create(EtherscanApi.class);
        transactionHistory = new ArrayList<>();
    }

    public static void main(String[] args) {
        EthereumWallet wallet = new EthereumWallet(null);
        File destinationDir = new File(System.getProperty("java.io.tmpdir"));

        try {
            String password = wallet.getWalletPassword(null);

            Credentials credentials = wallet.loadOrCreateWallet(password, destinationDir);
            String address = credentials.getAddress();
            System.out.println("Адрес кошелька: " + address);

            String mnemonic = wallet.getLastGeneratedMnemonic();
            if (mnemonic != null) {
                wallet.saveMnemonic(null, mnemonic);
                System.out.println("Мнемоническая фраза: " + mnemonic);
                System.out.println("Сохраните эту фразу в безопасном месте!");
            }

            BigDecimal balance = wallet.checkBalance(address);
            System.out.println("Баланс для " + address + ": " + balance + " Sepolia ETH");

            wallet.syncTransactions(address);
            wallet.printTransactionHistory();
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            e.printStackTrace();
        } finally {
            wallet.shutdown();
        }
    }

    public Credentials loadOrCreateWallet(String password, File destinationDirectory) throws Exception {
        if (!destinationDirectory.exists()) {
            boolean created = destinationDirectory.mkdirs();
            if (!created) {
                throw new Exception("Не удалось создать директорию для кошелька");
            }
        }

        File walletFile = new File(destinationDirectory, WALLET_FILE_NAME);

        if (walletFile.exists() && walletFile.isFile() && walletFile.canRead()) {
            try {
                Credentials credentials = WalletUtils.loadCredentials(password, walletFile);
                return credentials;
            } catch (Exception e) {
                throw new Exception("Не удалось загрузить кошелек: неверный пароль или поврежденный файл", e);
            }
        } else {
            String mnemonic = generateMnemonic();
            lastGeneratedMnemonic = mnemonic;
            ECKeyPair ecKeyPair = mnemonic != null ? deriveKeyPairFromMnemonic(mnemonic) : Keys.createEcKeyPair();
            Credentials credentials = Credentials.create(ecKeyPair);

            WalletUtils.generateWalletFile(password, ecKeyPair, destinationDirectory, true);
            File[] newFiles = destinationDirectory.listFiles((dir, name) -> name.startsWith("UTC--") && name.endsWith(".json"));
            if (newFiles != null && newFiles.length > 0) {
                File generatedFile = newFiles[0];
                if (!generatedFile.getName().equals(WALLET_FILE_NAME)) {
                    boolean renamed = generatedFile.renameTo(walletFile);
                    if (!renamed) {
                        throw new Exception("Не удалось переименовать файл кошелька");
                    }
                }
            }
            return credentials;
        }
    }

//    public Credentials restoreWallet(String mnemonic, String password, File destinationDirectory) throws Exception {
//        if (!destinationDirectory.exists()) {
//            destinationDirectory.mkdirs();
//        }
//
//        ECKeyPair ecKeyPair = deriveKeyPairFromMnemonic(mnemonic);
//        Credentials credentials = Credentials.create(ecKeyPair);
//
//        File walletFile = new File(destinationDirectory, WALLET_FILE_NAME);
//        WalletUtils.generateWalletFile(password, ecKeyPair, destinationDirectory, true);
//        File[] newFiles = destinationDirectory.listFiles((dir, name) -> name.startsWith("UTC--") && name.endsWith(".json"));
//        if (newFiles != null && newFiles.length > 0) {
//            File generatedFile = newFiles[0];
//            if (!generatedFile.getName().equals(WALLET_FILE_NAME)) {
//                boolean renamed = generatedFile.renameTo(walletFile);
//                if (!renamed) {
//                    throw new Exception("Не удалось переименовать файл кошелька");
//                }
//            }
//        }
//        lastGeneratedMnemonic = mnemonic;
//        saveMnemonic(context, mnemonic);
//        return credentials;
//    }

    private String generateMnemonic() {
        try {
            List<String> mnemonic = MnemonicCode.INSTANCE.toMnemonic(new SecureRandom().generateSeed(16));
            return String.join(" ", mnemonic);
        } catch (MnemonicException e) {
            throw new RuntimeException("Ошибка генерации мнемонической фразы", e);
        }
    }

    private ECKeyPair deriveKeyPairFromMnemonic(String mnemonic) throws Exception {
        try {
            List<String> words = Arrays.asList(mnemonic.split("\\s+"));
            if (words.size() != 12) {
                throw new Exception("Мнемоническая фраза должна содержать 12 слов");
            }
            byte[] seed = MnemonicCode.INSTANCE.toSeed(words, "");
            org.bitcoinj.core.ECKey ecKey = org.bitcoinj.core.ECKey.fromPrivate(seed);
            BigInteger privateKey = new BigInteger(1, ecKey.getPrivKeyBytes());
            BigInteger publicKey = ecKey.getPubKeyPoint().getAffineXCoord().toBigInteger();
            return new ECKeyPair(privateKey, publicKey);
        } catch (MnemonicException e) {
            throw new Exception("Недействительная мнемоническая фраза", e);
        }
    }

    public String getLastGeneratedMnemonic() {
        return lastGeneratedMnemonic;
    }

    public BigDecimal checkBalance(String address) throws Exception {
        EthGetBalance ethGetBalance = web3j.ethGetBalance(address, DefaultBlockParameterName.LATEST).send();
        return Convert.fromWei(ethGetBalance.getBalance().toString(), Convert.Unit.ETHER);
    }

    public String sendTransaction(Credentials credentials, String recipientAddress, BigDecimal amountInEther) throws Exception {
        TransactionReceipt receipt = Transfer.sendFunds(
                web3j, credentials, recipientAddress, amountInEther, Convert.Unit.ETHER
        ).send();
        String txHash = receipt.getTransactionHash();
        syncTransactions(credentials.getAddress());
        return txHash;
    }

    public void syncTransactions(String address) {
        try {
            TransactionListResponse response = etherscanApi.getTransactions(
                    address, 0, "latest", "desc", ETHERSCAN_API_KEY
            ).execute().body();
            if (response != null && response.result != null) {
                transactionHistory.clear();
                for (TransactionListResponse.TransactionResult result : response.result) {
                    Transaction tx = new Transaction();
                    tx.txHash = result.hash;
                    tx.from = result.from;
                    tx.to = result.to;
                    tx.value = Convert.fromWei(result.value, Convert.Unit.ETHER).toString();
                    transactionHistory.add(tx);
                }
            }
        } catch (Exception e) {
            System.err.println("Ошибка синхронизации транзакций: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public List<Transaction> getLocalTransactions() {
        return new ArrayList<>(transactionHistory);
    }

    public void printTransactionHistory() {
        List<Transaction> transactions = getLocalTransactions();
        if (transactions.isEmpty()) {
            System.out.println("История транзакций пуста");
            return;
        }
        System.out.println("История транзакций:");
        for (Transaction tx : transactions) {
            System.out.println("Хэш: " + tx.txHash.substring(0, 10) + "...");
            System.out.println("От: " + tx.from.substring(0, 10) + "...");
            System.out.println("Кому: " + tx.to.substring(0, 10) + "...");
            System.out.println("Сумма: " + tx.value + " ETH");
            System.out.println("");
        }
    }

    private String getWalletPassword(Context context) {
        if (context != null) {
            SharedPreferences legacyPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String legacyPassword = legacyPrefs.getString(PREF_PASSWORD_KEY, null);
            if (legacyPassword != null) {
                try {
                    MasterKey masterKey = new MasterKey.Builder(context)
                            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                            .build();
                    SharedPreferences prefs = EncryptedSharedPreferences.create(
                            context,
                            PREFS_NAME,
                            masterKey,
                            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    );
                    prefs.edit().putString(PREF_PASSWORD_KEY, legacyPassword).apply();
                    legacyPrefs.edit().clear().apply();
                    return legacyPassword;
                } catch (Exception e) {
                    System.err.println("Ошибка миграции пароля: " + e.getMessage());
                }
            }

            try {
                MasterKey masterKey = new MasterKey.Builder(context)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();
                SharedPreferences prefs = EncryptedSharedPreferences.create(
                        context,
                        PREFS_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
                String password = prefs.getString(PREF_PASSWORD_KEY, null);
                if (password == null) {
                    password = generateSecurePassword();
                    prefs.edit().putString(PREF_PASSWORD_KEY, password).apply();
                }
                return password;
            } catch (Exception e) {
                System.err.println("Ошибка получения пароля: " + e.getMessage());
                return DEFAULT_PASSWORD;
            }
        } else {
            return DEFAULT_PASSWORD;
        }
    }

    private void saveMnemonic(Context context, String mnemonic) {
        if (context != null) {
            try {
                MasterKey masterKey = new MasterKey.Builder(context)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();
                SharedPreferences prefs = EncryptedSharedPreferences.create(
                        context,
                        PREFS_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
                prefs.edit().putString(PREF_MNEMONIC_KEY, mnemonic).apply();
                System.out.println("Мнемоническая фраза сохранена в EncryptedSharedPreferences");
            } catch (Exception e) {
                System.err.println("Ошибка сохранения мнемонической фразы: " + e.getMessage());
            }
        }
    }

    private String generateSecurePassword() {
        byte[] randomBytes = new byte[16];
        new SecureRandom().nextBytes(randomBytes);
        return Base64.getEncoder().encodeToString(randomBytes).substring(0, 16);
    }

    public void shutdown() {
        if (web3j != null) {
            web3j.shutdown();
        }
    }
}