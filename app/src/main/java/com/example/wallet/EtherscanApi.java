package com.example.wallet;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface EtherscanApi {
    @GET("api?module=account&action=txlist")
    Call<TransactionListResponse> getTransactions(
            @Query("address") String address,
            @Query("startblock") long startBlock,
            @Query("endblock") String endBlock,
            @Query("sort") String sort,
            @Query("apikey") String apiKey
    );
}
