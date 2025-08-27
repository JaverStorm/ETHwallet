package com.example.wallet;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "transactions")
public class Transaction {
    @PrimaryKey
    @NonNull
    public String txHash;
    public String from;
    public String to;
    public String value;
    @NonNull
    public long timestamp;
}