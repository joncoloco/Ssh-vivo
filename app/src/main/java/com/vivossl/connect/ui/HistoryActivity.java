package com.vivossl.connect.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.vivossl.connect.R;
import com.vivossl.connect.data.HistoryManager;
import com.vivossl.connect.model.HistoryEntry;
import com.vivossl.connect.util.TrafficFormatter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HistoryActivity extends AppCompatActivity {
    private HistoryManager manager;
    private RecyclerView recycler;
    private TextView tvEmpty;
    private final SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        manager = new HistoryManager(this);
        recycler = findViewById(R.id.recyclerHistory);
        tvEmpty = findViewById(R.id.tvEmptyHistory);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnClearHistory).setOnClickListener(v -> {
            manager.clear();
            loadHistory();
        });

        loadHistory();
    }

    private void loadHistory() {
        List<HistoryEntry> entries = manager.getAll();
        tvEmpty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
        recycler.setAdapter(new Adapter(entries));
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        private final List<HistoryEntry> items;
        Adapter(List<HistoryEntry> items) { this.items = items; }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_history, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            HistoryEntry e = items.get(position);
            h.tvTitle.setText(e.action + " · " + e.profileName);
            h.tvTitle.setTextColor(ContextCompat.getColor(
                    HistoryActivity.this, e.success ? R.color.accent_green : R.color.accent_red
            ));
            String meta = fmt.format(new Date(e.timestamp))
                    + " · " + e.host + ":" + e.port
                    + (e.latencyMs >= 0 ? " · " + e.latencyMs + " ms" : "")
                    + ((e.bytesIn > 0 || e.bytesOut > 0)
                    ? " · RX " + TrafficFormatter.formatBytes(e.bytesIn) + " / TX " + TrafficFormatter.formatBytes(e.bytesOut)
                    : "");
            h.tvMeta.setText(meta);
            h.tvDetail.setText(e.detail);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvTitle, tvMeta, tvDetail;
            VH(@NonNull View v) {
                super(v);
                tvTitle = v.findViewById(R.id.tvHistTitle);
                tvMeta = v.findViewById(R.id.tvHistMeta);
                tvDetail = v.findViewById(R.id.tvHistDetail);
            }
        }
    }
}
