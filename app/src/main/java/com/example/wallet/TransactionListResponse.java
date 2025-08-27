package com.example.wallet;

import java.util.List;

public class TransactionListResponse {
    public String status;
    public String message;
    public List<TransactionResult> result;

    public static class TransactionResult {
        public String hash;
        public String from;
        public String to;
        public String value;
        public String timeStamp;
        public String isError;
    }
}
