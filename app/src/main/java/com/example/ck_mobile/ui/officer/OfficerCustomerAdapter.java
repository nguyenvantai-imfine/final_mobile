package com.example.ck_mobile.ui.officer;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

public class OfficerCustomerAdapter extends RecyclerView.Adapter<OfficerCustomerAdapter.CustomerViewHolder> {
    private final List<BankDataRepository.CustomerRecord> items = new ArrayList<>();

    public void submitList(List<BankDataRepository.CustomerRecord> customers) {
        items.clear();
        if (customers != null) items.addAll(customers);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CustomerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_officer_customer, parent, false);
        return new CustomerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CustomerViewHolder holder, int position) {
        BankDataRepository.CustomerRecord customer = items.get(position);
        holder.name.setText(display(customer.fullName, "Chưa cập nhật tên"));
        holder.phone.setText("Điện thoại: " + display(customer.phone, "Chưa cập nhật"));
        holder.email.setText(customer.email == null || customer.email.trim().isEmpty()
                ? "Email: Chưa cập nhật" : "Email: " + customer.email);
        holder.account.setText("Tài khoản thanh toán: " + display(
                customer.accountNumber, "Chưa có tài khoản thanh toán"));
        holder.accountCount.setText("Tổng số tài khoản: " + customer.accountCount);
        holder.status.setText("Trạng thái: " + statusLabel(customer.status));
        holder.kyc.setText("eKYC: " + statusLabel(customer.kycStatus));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private static String display(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private static String statusLabel(String status) {
        if ("ACTIVE".equalsIgnoreCase(status)) return "Đang hoạt động";
        if ("LOCKED".equalsIgnoreCase(status)) return "Đã khóa";
        if ("APPROVED".equalsIgnoreCase(status)) return "Đã duyệt";
        if ("PENDING".equalsIgnoreCase(status)) return "Đang chờ duyệt";
        if ("REJECTED".equalsIgnoreCase(status)) return "Từ chối";
        if ("NONE".equalsIgnoreCase(status)) return "Chưa có hồ sơ";
        return status == null ? "Chưa cập nhật" : status;
    }

    static class CustomerViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView phone;
        final TextView email;
        final TextView account;
        final TextView accountCount;
        final TextView status;
        final TextView kyc;

        CustomerViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.tv_officer_customer_name);
            phone = itemView.findViewById(R.id.tv_officer_customer_phone);
            email = itemView.findViewById(R.id.tv_officer_customer_email);
            account = itemView.findViewById(R.id.tv_officer_customer_account);
            accountCount = itemView.findViewById(R.id.tv_officer_customer_account_count);
            status = itemView.findViewById(R.id.tv_officer_customer_status);
            kyc = itemView.findViewById(R.id.tv_officer_customer_kyc);
        }
    }
}
