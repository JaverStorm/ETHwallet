package com.example.wallet;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.ViewHolder> {
    private List<Transaction> transactions;
    private String walletAddress;

    public TransactionAdapter(List<Transaction> transactions, String walletAddress) {
        this.transactions = transactions;
        this.walletAddress = walletAddress;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_transaction, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Transaction tx = transactions.get(position);
        holder.txHashTextView.setText("Хэш: " + tx.txHash);

        String maskedFrom = maskAddress(tx.from);
        holder.fromTextView.setText("От: " + maskedFrom);

        String maskedTo = maskAddress(tx.to);
        holder.toTextView.setText("Кому: " + maskedTo);

        try {
            double value = Double.parseDouble(tx.value);
            if (tx.to.equalsIgnoreCase(walletAddress)) {
                holder.valueTextView.setText("Сумма: +" + Math.abs(value) + " ETH");
                holder.valueTextView.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.holo_green_dark));
            } else if (tx.from.equalsIgnoreCase(walletAddress)) {
                holder.valueTextView.setText("Сумма: -" + Math.abs(value) + " ETH");
                holder.valueTextView.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.holo_red_dark));
            } else {
                holder.valueTextView.setText("Сумма: " + value + " ETH");
                holder.valueTextView.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.black));
            }
        } catch (NumberFormatException e) {
            holder.valueTextView.setText(" " + tx.value + " ETH");
            holder.valueTextView.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.black));
        }

        if (tx.timestamp > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("HH:mm dd.MM.yyyy", Locale.getDefault());
            String dateTime = sdf.format(new Date(tx.timestamp * 1000));
            holder.dateTextView.setText(dateTime);
        } else {
            holder.dateTextView.setText("неизвестно");
        }
    }

    @Override
    public int getItemCount() {
        return transactions.size();
    }

    public void updateTransactions(List<Transaction> newTransactions) {
        this.transactions = newTransactions;
        notifyDataSetChanged();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txHashTextView, fromTextView, toTextView, valueTextView, dateTextView;

        ViewHolder(View itemView) {
            super(itemView);
            txHashTextView = itemView.findViewById(R.id.txHashTextView);
            fromTextView = itemView.findViewById(R.id.fromTextView);
            toTextView = itemView.findViewById(R.id.toTextView);
            valueTextView = itemView.findViewById(R.id.valueTextView);
            dateTextView = itemView.findViewById(R.id.dateTextView);
        }
    }

    private String maskAddress(String address) {
        if (address == null || address.length() <= 9) {
            return address;
        }
        String firstPart = address.substring(0, 5);
        String lastPart = address.substring(address.length() - 4);
        return firstPart + "****" + lastPart;
    }
}