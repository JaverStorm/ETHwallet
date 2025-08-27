package com.example.wallet;

import android.content.Context;
import android.util.Log;
import androidx.room.Room;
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
import java.security.Security;
import java.util.ArrayList;
import java.util.List;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

public class WalletManager {
    public static final String WALLET_FILE_NAME = "wallet.json";
    private static final String INFURA_URL = "https://sepolia.infura.io/v3/2c270aa573a7460ab47457380af18087";
    private static final String ETHERSCAN_API_URL = "https://api-sepolia.etherscan.io/";
    private static final String ETHERSCAN_API_KEY = "S1SVQPSCDA48Q7XQEGTNIRQNFRUD4B51GP";
    private static final String TAG = "WalletManager";
    private Web3j web3j;
    private TransactionDatabase db;
    private EtherscanApi etherscanApi;
    private String lastGeneratedMnemonic;
    private Context context;

    static {
        Security.removeProvider("BC");
        Security.addProvider(new BouncyCastleProvider());
    }

    public WalletManager(Context context) {
        this.context = context;
        web3j = Web3j.build(new HttpService(INFURA_URL));
        db = TransactionDatabase.buildDatabase(context);
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(ETHERSCAN_API_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        etherscanApi = retrofit.create(EtherscanApi.class);
    }

    public Credentials loadOrCreateWallet(String password, File destinationDirectory, boolean generateNewMnemonic) throws Exception {
        if (!destinationDirectory.exists()) {
            boolean created = destinationDirectory.mkdirs();
            if (!created) {
                throw new Exception("Не удалось создать директорию для кошелька");
            }
        }

        File walletFile = new File(destinationDirectory, WALLET_FILE_NAME);
        Log.d(TAG, "Загрузка кошелька из: " + walletFile.getAbsolutePath());

        if (walletFile.exists() && walletFile.isFile() && walletFile.canRead()) {
            Log.d(TAG, "Файл кошелька существует, попытка загрузки с паролем");
            try {
                Credentials credentials = WalletUtils.loadCredentials(password, walletFile);
                Log.d(TAG, "Кошелек успешно загружен, адрес: " + credentials.getAddress());
                return credentials;
            } catch (Exception e) {
                Log.e(TAG, "Ошибка загрузки кошелька: " + e.getMessage(), e);
                throw new Exception("Не удалось загрузить кошелек: неверный пароль или поврежденный файл", e);
            }
        } else {
            Log.d(TAG, "Файл кошелька не существует или не читаем, создание нового кошелька");
            String mnemonic = generateNewMnemonic ? generateMnemonic() : null;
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
                    Log.d(TAG, "Файл кошелька переименован в: " + walletFile.getAbsolutePath());
                }
            }
            Log.d(TAG, "Новый кошелек создан, адрес: " + credentials.getAddress());
            return credentials;
        }
    }

    public Credentials restoreWallet(String mnemonic, String password, File destinationDirectory) throws Exception {
        if (!destinationDirectory.exists()) {
            destinationDirectory.mkdirs();
        }

        ECKeyPair ecKeyPair = deriveKeyPairFromMnemonic(mnemonic);
        Credentials credentials = Credentials.create(ecKeyPair);

        File walletFile = new File(destinationDirectory, WALLET_FILE_NAME);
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
        lastGeneratedMnemonic = mnemonic;
        Log.d(TAG, "Кошелек восстановлен, адрес: " + credentials.getAddress());
        return credentials;
    }

    private String generateMnemonic() {
        try {
            List<String> mnemonic = MnemonicCode.INSTANCE.toMnemonic(new SecureRandom().generateSeed(16));
            String mnemonicString = String.join(" ", mnemonic);
            Log.d(TAG, "Сгенерирована мнемоническая фраза");
            return mnemonicString;
        } catch (MnemonicException e) {
            Log.e(TAG, "Ошибка генерации мнемонической фразы: " + e.getMessage(), e);
            throw new RuntimeException("Ошибка генерации мнемонической фразы", e);
        }
    }

    private ECKeyPair deriveKeyPairFromMnemonic(String mnemonic) throws Exception {
        try {
            List<String> words = List.of(mnemonic.split("\\s+"));
            if (words.size() != 12) {
                throw new Exception("Мнемоническая фраза должна содержать 12 слов");
            }
            byte[] seed = MnemonicCode.INSTANCE.toSeed(words, "");
            org.bitcoinj.core.ECKey ecKey = org.bitcoinj.core.ECKey.fromPrivate(seed);
            BigInteger privateKey = new BigInteger(1, ecKey.getPrivKeyBytes());
            BigInteger publicKey = ecKey.getPubKeyPoint().getAffineXCoord().toBigInteger();
            Log.d(TAG, "Ключи из мнемонической фразы успешно созданы");
            return new ECKeyPair(privateKey, publicKey);
        } catch (MnemonicException e) {
            Log.e(TAG, "Недействительная мнемоническая фраза: " + e.getMessage(), e);
            throw new Exception("Недействительная мнемоническая фраза", e);
        }
    }

    public String getLastGeneratedMnemonic() {
        return lastGeneratedMnemonic;
    }

    public BigDecimal checkBalance(String address) throws Exception {
        EthGetBalance ethGetBalance = web3j.ethGetBalance(address, DefaultBlockParameterName.LATEST).sendAsync().get();
        BigDecimal balance = Convert.fromWei(ethGetBalance.getBalance().toString(), Convert.Unit.ETHER);
        Log.d(TAG, "Баланс для " + address + ": " + balance + " ETH");
        return balance;
    }

    public String sendTransaction(Credentials credentials, String recipientAddress, BigDecimal amountInEther) throws Exception {
        TransactionReceipt receipt = Transfer.sendFunds(
                web3j, credentials, recipientAddress, amountInEther, Convert.Unit.ETHER
        ).sendAsync().get();
        String txHash = receipt.getTransactionHash();
        Log.d(TAG, "Транзакция отправлена: " + txHash);
        return txHash;
    }

    public void syncTransactions(String address) {
        try {
            TransactionListResponse response = etherscanApi.getTransactions(
                    address, 0, "latest", "desc", ETHERSCAN_API_KEY
            ).execute().body();
            if (response != null && response.result != null) {
                List<Transaction> transactions = new ArrayList<>();
                for (TransactionListResponse.TransactionResult result : response.result) {
                    Transaction tx = new Transaction();
                    tx.txHash = result.hash;
                    tx.from = result.from;
                    tx.to = result.to;
                    tx.value = Convert.fromWei(result.value, Convert.Unit.ETHER).toString();
                    transactions.add(tx);
                }
                db.transactionDao().insertAll(transactions);
                Log.d(TAG, "Транзакции синхронизированы, добавлено: " + transactions.size());
            }
        } catch (Exception e) {
            Log.e(TAG, "Ошибка синхронизации транзакций: " + e.getMessage(), e);
        }
    }

    public List<Transaction> getLocalTransactions() {
        List<Transaction> transactions = db.transactionDao().getAll();
        Log.d(TAG, "Загружено локальных транзакций: " + transactions.size());
        return transactions;
    }

    public void shutdown() {
        if (web3j != null) {
            web3j.shutdown();
        }
        if (db != null) {
            db.close();
        }
        Log.d(TAG, "WalletManager shutdown");
    }
}